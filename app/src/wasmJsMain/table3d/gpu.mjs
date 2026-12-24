// APP-120: the 3D table's Gpu3d.kt in the browser, over Filament's JavaScript API (WebGL 2); WebGpu.kt calls it. Loaded when the 3D table is first opened.
// app/build.gradle.kts puts it in the site's table3d/ and writes Filament's version in it: filament.js and filament.wasm lie in a folder of that name.
const here = new URL('.', import.meta.url), lib = new URL('@FILAMENT@/', here), MATERIALS = ['terrain', 'sprite', 'ghost', 'highlight']

const get = async url => { const r = await fetch(url); if (!r.ok) throw new Error(`${r.status} ${url.pathname}`); return r }
const script = url => new Promise((ok, no) => {
  const s = document.createElement('script'); s.src = url; s.onload = ok; s.onerror = () => { s.remove(); no(new Error(url.pathname)) }; document.head.appendChild(s)
})
/** The colours of a canvas's pixels times their alpha, as Filament wants them. */
const premultiply = d => { for (let i = 0; i < d.length; i += 4) { const a = d[i + 3]; if (a < 255) for (let k = i; k < i + 3; k++) d[k] = Math.round(d[k] * a / 255) } return d }

let files, started
/** Everything there is to download, once a visit; tried again at the next opening when it failed. */
const download = () => files ??= (async () => {
  const tiles = async () => {
    const bmp = await createImageBitmap(await (await get(new URL('../terrain/terrain.png', here))).blob())
    const x = new OffscreenCanvas(bmp.width, bmp.height).getContext('2d', { willReadFrequently: true }); x.drawImage(bmp, 0, 0)
    return { px: bmp.width, layers: bmp.height / bmp.width, data: premultiply(new Uint8Array(x.getImageData(0, 0, bmp.width, bmp.height).data.buffer)) }
  }
  const [stone, mats] = await Promise.all([
    tiles(),
    Promise.all(MATERIALS.map(async m => new Uint8Array(await (await get(new URL(`materials/${m}.filamat`, here))).arrayBuffer()))),
    get(new URL('filament.wasm', lib)).then(r => r.arrayBuffer()),   // Filament says nothing when its own download of it fails; this one leaves it in the browser's cache
    globalThis.Filament ?? script(new URL('filament.js', lib)),
  ])
  await (started ??= new Promise(ok => Filament.init([], ok)))
  return { stone, mats }
})().catch(e => { files = undefined; throw e })

/** `window.table3dTime` (below) times the table opened last. */
let latest = null

export async function open(lost) {
  const { stone, mats } = await download()
  const F = globalThis.Filament, canvas = document.createElement('canvas')
  // under the page's own canvas (Compose's), which has a hole where the table goes
  canvas.style.cssText = 'position:fixed;z-index:-1;left:0;top:0;width:0;height:0'
  document.body.appendChild(canvas)
  try { return latest = new Table(F, canvas, stone, mats, lost) } catch (e) { canvas.remove(); throw e }
}

class Table {
  constructor(F, canvas, stone, mats, lost) {
    if (!canvas.getContext('webgl2', { alpha: false, antialias: false, depth: true, powerPreference: 'high-performance' })) throw new Error('WebGL 2')
    this.F = F; this.canvas = canvas; this.stone = stone
    this.onLost = e => { e.preventDefault(); if (!this.stopped) lost() }
    canvas.addEventListener('webglcontextlost', this.onLost)
    const engine = this.engine = F.Engine.create(canvas, { powerPreference: 'high-performance' })
    this.entities = F.EntityManager.get(); this.transforms = engine.getTransformManager(); this.lights = engine.getLightManager()
    this.scene = engine.createScene(); this.view = engine.createView(); this.renderer = engine.createRenderer(); this.swap = engine.createSwapChain()
    this.renderer.setClearOptions({ clear: true, clearColor: [0, 0, 0, 1] })   // the picture's padding too, which bloom reads (APP-218)
    this.eye = this.entities.create(); this.camera = engine.createCamera(this.eye)
    this.view.setScene(this.scene); this.view.setCamera(this.camera)
    this.view.setAntiAliasing(F.View$AntiAliasing.FXAA); this.view.setShadowType(F.View$ShadowType.DPCF)
    this.materials = mats.map(m => engine.createMaterial(m))
    const clamp = F.WrapMode.CLAMP_TO_EDGE
    this.samplers = [   // GpuSampler's order
      new F.TextureSampler(F.MinFilter.LINEAR_MIPMAP_LINEAR, F.MagFilter.LINEAR, clamp),
      new F.TextureSampler(F.MinFilter.NEAREST, F.MagFilter.NEAREST, clamp),
      new F.TextureSampler(F.MinFilter.NEAREST_MIPMAP_LINEAR, F.MagFilter.NEAREST, F.WrapMode.REPEAT),
    ]
    this.w = 0; this.h = 0; this.now = {}
    this.moved = false; this.ran = -1; this.raf = 0; this.stopped = false; this.closed = false
  }

  // ---- what is drawn
  instance(material) { return this.materials[material].createInstance() }
  set1(mi, name, x) { mi.setFloatParameter(name, x) }
  set3(mi, name, x, y, z) { mi.setFloat3Parameter(name, [x, y, z]) }
  set4(mi, name, x, y, z, w) { mi.setFloat4Parameter(name, [x, y, z, w]) }
  setMatrix(mi, name, m) { mi.setMat4Parameter(name, m) }
  setTexture(mi, name, texture, sampler) { mi.setTextureParameter(name, texture, this.samplers[sampler]) }
  onlyBehind(mi) { mi.setDepthFunc(this.F.CompareFunc.LESS) }

  normals(a) {
    const n = a.length / 3, b = new this.F.SurfaceOrientation$Builder(); b.vertexCount(n); b.normals(a, 0)
    const o = b.build(), q = o.getQuatsFloat4(n); o.delete()   // build() took the builder with it
    return q
  }
  vertices(count, layout) {
    const F = this.F, VA = F.VertexAttribute, T = F.VertexBuffer$AttributeType, b = F.VertexBuffer.Builder().vertexCount(count).bufferCount(layout === 2 ? 4 : 2).attribute(VA.POSITION, 0, T.FLOAT3, 0, 12)
    if (layout === 0) b.attribute(VA.COLOR, 1, T.FLOAT4, 0, 16)
    else if (layout === 1) b.attribute(VA.UV0, 1, T.FLOAT2, 0, 8)
    else b.attribute(VA.TANGENTS, 1, T.FLOAT4, 0, 16).attribute(VA.COLOR, 2, T.FLOAT4, 0, 16).attribute(VA.UV0, 3, T.FLOAT2, 0, 12).attribute(VA.UV1, 3, T.FLOAT, 8, 12)
    return b.build(this.engine)
  }
  fill(vb, buffer, data) { vb.setBufferAt(this.engine, buffer, data) }
  indices(count, data) {
    const ib = this.F.IndexBuffer.Builder().indexCount(count).bufferType(this.F.IndexBuffer$IndexType.UINT).build(this.engine)
    ib.setBuffer(this.engine, data)
    return ib
  }
  node(vb, ib, mi, x, y, z, hx, hy, hz, priority, casts, receives) {
    const e = this.entities.create()
    this.F.RenderableManager.Builder(1).boundingBox({ center: [x, y, z], halfExtent: [hx, hy, hz] }).geometry(0, this.F.RenderableManager$PrimitiveType.TRIANGLES, vb, ib).material(0, mi)
      .priority(priority).castShadows(casts).receiveShadows(receives).build(this.engine, e)
    return e
  }
  show(e) { this.scene.addEntity(e) }
  hide(e) { this.scene.remove(e) }
  place(e, m) {
    if (!this.transforms.hasComponent(e)) this.transforms.create(e)
    const i = this.transforms.getInstance(e); this.transforms.setTransform(i, m); i.delete()
  }
  /** `data`: rows of RGBA, premultiplied; `layers` pictures one under another when it is a texture array. */
  picture(data, w, h, layers, mipmaps) {
    const F = this.F, S = F.Texture$Sampler, U = F.Texture$Usage
    const b = F.Texture.Builder().width(w).height(h).levels(mipmaps ? 32 - Math.clz32(Math.max(w, h)) : 1).sampler(layers ? S.SAMPLER_2D_ARRAY : S.SAMPLER_2D).format(F.Texture$InternalFormat.SRGB8_A8)
    if (layers) b.depth(layers)
    if (mipmaps) b.usage(U.DEFAULT.value | U.GEN_MIPMAPPABLE.value)
    const t = b.build(this.engine), send = () => t.setImage(this.engine, 0, F.PixelBuffer(data, F.PixelDataFormat.RGBA, F.PixelDataType.UBYTE))
    if (layers) {
      // Filament's JavaScript setImage sends one layer of a texture array, whatever its depth: the call is widened to all of them as it passes
      this.engine.execute()
      const gl = this.engine.context, sub = gl.texSubImage3D
      gl.texSubImage3D = (target, level, x, y, z, tw, th, d, format, type) => sub.call(gl, target, level, x, y, z, tw, th, layers, format, type, data, 0)
      try { send(); this.engine.execute() } finally { delete gl.texSubImage3D }
    } else send()
    if (mipmaps) t.generateMipmaps(this.engine)
    return t
  }
  /** Rows of a unit sheet: `rows` holds each one's place in it and its number of frames. */
  sheet(bmp, fw, fh, rows, w) {
    const n = rows.length / 2, x = new OffscreenCanvas(w, n * fh).getContext('2d', { willReadFrequently: true })
    for (let i = 0; i < n; i++) x.drawImage(bmp, 0, rows[2 * i] * fh, rows[2 * i + 1] * fw, fh, 0, i * fh, rows[2 * i + 1] * fw, fh)
    return this.picture(premultiply(new Uint8Array(x.getImageData(0, 0, w, n * fh).data.buffer)), w, n * fh, 0, false)
  }
  tiles() { return this.picture(this.stone.data, this.stone.px, this.stone.px, this.stone.layers, true) }

  light(r, g, b, lumens, falloff, x, y, z) {
    const e = this.entities.create()
    this.F.LightManager.Builder(this.F.LightManager$Type.POINT).color([r, g, b]).intensity(lumens).falloff(falloff).position([x, y, z]).build(this.engine, e)
    this.scene.addEntity(e)
    return e
  }
  lit(e, what) { const i = this.lights.getInstance(e); what(i); i.delete() }
  lightColour(e, r, g, b) { this.lit(e, i => this.lights.setColor(i, [r, g, b])) }
  lightAt(e, x, y, z) { this.lit(e, i => this.lights.setPosition(i, [x, y, z])) }
  lightStrength(e, lumens) { this.lit(e, i => this.lights.setIntensity(i, lumens)) }

  dropEntity(e) { this.scene.remove(e); this.engine.destroyEntity(e); e.delete() }
  dropInstance(o) { this.engine.destroyMaterialInstance(o) }
  dropVertices(o) { this.engine.destroyVertexBuffer(o) }
  dropIndices(o) { this.engine.destroyIndexBuffer(o) }
  dropTexture(o) { this.engine.destroyTexture(o) }

  // ---- the look
  sky(r, g, b) { this.skybox = this.F.Skybox.Builder().color([r, g, b, 1]).build(this.engine); this.scene.setSkybox(this.skybox) }
  ambient(r, g, b) { this.sh = this.F.IndirectLight.Builder().irradianceSh(1, [r, g, b]).intensity(1).build(this.engine); this.scene.setIndirectLight(this.sh) }
  sun(r, g, b, lux, x, y, z, radius, mapSize, constantBias, normalBias) {
    this.sunlight = this.entities.create()
    this.F.LightManager.Builder(this.F.LightManager$Type.SUN).color([r, g, b]).intensity(lux).direction([x, y, z]).sunAngularRadius(radius).castShadows(true)
      .shadowOptions({ mapSize, shadowCascades: 1, constantBias, normalBias, stable: false }).build(this.engine, this.sunlight)
    this.scene.addEntity(this.sunlight)
  }
  exposure(aperture, shutter, iso) { this.camera.setExposure(aperture, shutter, iso) }
  grading(contrast, saturation, vibrance) {
    this.colours = this.F.ColorGrading.Builder().toneMapping(this.F.ColorGrading$ToneMapping.FILMIC).contrast(contrast).saturation(saturation).vibrance(vibrance).build(this.engine)
    this.view.setColorGrading(this.colours)
  }
  bloom(enabled, strength, levels) { this.view.setBloomOptions(this.now.bloom = { enabled, strength, threshold: true, levels }) }
  vignette(midPoint, feather, roundness, r, g, b) { this.view.setVignetteOptions({ enabled: true, midPoint, feather, roundness, color: [r, g, b, 1] }) }
  fog(density, maximumOpacity, r, g, b, height, heightFalloff, distance) { this.view.setFogOptions({ enabled: true, density, maximumOpacity, color: [r, g, b], height, heightFalloff, distance }) }
  occlusion(enabled, radius, intensity, power) { this.view.setAmbientOcclusionOptions(this.now.occlusion = { enabled, radius, intensity, power }) }
  resolution(scale) {   // unlike the others, this one wants every field
    this.now.scale = scale; const v = this.view
    v.setDynamicResolutionOptions(v.setDynamicResolutionOptionsDefaults({ enabled: scale !== 1, homogeneousScaling: true, minScale: [scale, scale], maxScale: [scale, scale] }))
  }

  // ---- the camera and the frames
  lens(fov, aspect, near, far) { this.now.lens = [fov, aspect, near, far]; this.camera.setProjectionFov(fov, aspect, near, far, this.F.Camera$Fov.VERTICAL); this.turned() }
  look(...a) { this.now.look = a; this.camera.lookAt(a.slice(0, 3), a.slice(3), [0, 1, 0]); this.turned() }
  /** Where the table is on the page, in its own pixels; true when its size in the screen's changed. */
  at(x, y, w, h, pw, ph) {
    Object.assign(this.canvas.style, { left: x + 'px', top: y + 'px', width: w + 'px', height: h + 'px' })
    if (this.w === pw && this.h === ph) return false
    this.size(pw, ph)
    return true
  }
  size(w, h) { this.w = w; this.h = h; this.canvas.width = w; this.canvas.height = h; this.view.setViewport([0, 0, w, h]) }   // empties the picture, so the next must follow at once
  /**
   * The camera moved: the table is drawn in the same browser frame as the layer on top (Compose's), so the rings stay at the figures' feet. When that layer
   * was drawn after this frame's [nextFrame], the table is drawn once more, and asks for its next frame after it, so that from then on it comes second.
   */
  turned() {
    this.moved = true
    if (this.ran !== document.timeline.currentTime || this.late) return
    this.late = true
    queueMicrotask(() => {
      this.late = false
      if (this.stopped) return
      if (this.moved) this.draw()
      if (this.raf) { cancelAnimationFrame(this.raf); this.raf = requestAnimationFrame(this.tick) }
    })
  }
  nextFrame(then) {
    this.tick = t => {
      this.raf = 0; this.ran = document.timeline.currentTime
      then(t)
      if (this.moved && !this.stopped && this.w) this.draw()
    }
    this.raf = requestAnimationFrame(this.tick)
  }
  /** False when Filament refused the frame because the graphics card is behind; `force` draws all the same. */
  draw(force) {
    const ok = this.renderer.beginFrame(this.swap) || !!force
    if (ok) { this.renderer.renderView(this.view); this.renderer.endFrame(); this.moved = false }
    this.engine.execute()
    return ok
  }

  /** "NVIDIA GeForce RTX 3060 Laptop GPU" out of "ANGLE (NVIDIA, NVIDIA GeForce RTX 3060 Laptop GPU (0x00002560) Direct3D11 vs_5_0 ps_5_0, D3D11)". */
  card() {
    const gl = this.engine.context, all = String(gl.getParameter(gl.getExtension('WEBGL_debug_renderer_info')?.UNMASKED_RENDERER_WEBGL ?? gl.RENDERER))
    return (/^ANGLE \([^,]*, (.*), [^,]*\)$/.exec(all)?.[1] ?? all).replace(/ \(0x.*| Direct3D.*/, '')
  }

  stop() { this.stopped = true; if (this.raf) cancelAnimationFrame(this.raf); this.raf = 0 }
  close() {
    if (this.closed) return
    this.closed = true; this.stop()
    if (latest === this) latest = null
    const e = this.engine, gl = e.context
    this.canvas.removeEventListener('webglcontextlost', this.onLost)
    try {
      if (this.sunlight) this.dropEntity(this.sunlight)
      this.materials.forEach(m => e.destroyMaterial(m)); this.samplers.forEach(s => s.delete())
      if (this.skybox) e.destroySkybox(this.skybox)
      if (this.sh) e.destroyIndirectLight(this.sh)
      if (this.colours) e.destroyColorGrading(this.colours)
      e.destroyRenderer(this.renderer); e.destroyView(this.view); e.destroyScene(this.scene); e.destroyCameraComponent(this.eye); e.destroySwapChain(this.swap)
      this.F.Engine.destroy(e)
    } finally {
      // a browser keeps only about 16 of these, and lets go of them when it pleases
      gl.getExtension('WEBGL_lose_context')?.loseContext()
      this.canvas.remove()
    }
  }

  /** The graphics card's time for one frame, in ms: its last pixel is read back, so all its work is done. */
  timed() {
    const gl = this.engine.context, t = performance.now(), was = gl.getParameter(gl.READ_FRAMEBUFFER_BINDING)
    this.draw(true)
    gl.bindFramebuffer(gl.READ_FRAMEBUFFER, null); gl.readPixels(0, 0, 1, 1, gl.RGBA, gl.UNSIGNED_BYTE, new Uint8Array(4)); gl.bindFramebuffer(gl.READ_FRAMEBUFFER, was)
    return performance.now() - t
  }
}

/**
 * Times the table on the screen, drawn `frames` times from a camera that goes round it a little each time, with no need of the browser's own frames (a hidden
 * page has none). `settings`: { width, height, occlusion, bloom, scale }, each as it is now when left out. In ms: the middle one and the slowest in twenty.
 */
function time(frames = 300, settings = {}) {
  const t = latest; if (!t?.now.look) return null
  const { look, occlusion, bloom, scale = 1, lens } = t.now, w = t.w, h = t.h
  const set = (o, b, s, pw, ph) => {
    t.view.setAmbientOcclusionOptions({ ...occlusion, enabled: o }); t.view.setBloomOptions({ ...bloom, enabled: b }); t.resolution(s); t.size(pw, ph)
    t.camera.setProjectionFov(lens[0], pw / ph, lens[2], lens[3], t.F.Camera$Fov.VERTICAL)
  }
  const pw = settings.width ?? w, ph = settings.height ?? h, ms = []
  set(settings.occlusion ?? occlusion.enabled, settings.bloom ?? bloom.enabled, settings.scale ?? scale, pw, ph)
  try {
    for (let i = -10; i < frames; i++) {   // the first ten are not counted
      const a = (i + 10) * 0.01, c = Math.cos(a), s = Math.sin(a), dx = look[0] - look[3], dz = look[2] - look[5]
      t.camera.lookAt([look[3] + dx * c - dz * s, look[1], look[5] + dx * s + dz * c], look.slice(3), [0, 1, 0])
      const took = t.timed(); if (i >= 0) ms.push(took)
    }
  } finally {
    set(occlusion.enabled, bloom.enabled, scale, w, h); t.camera.lookAt(look.slice(0, 3), look.slice(3), [0, 1, 0]); t.draw(true)
  }
  ms.sort((a, b) => a - b)
  const at = p => Math.round(ms[Math.floor(p * (ms.length - 1))] * 100) / 100
  return { card: t.card(), size: `${pw}x${ph}`, median: at(0.5), slowest5: at(0.95) }
}
if (new URLSearchParams(location.search).has('3d')) window.table3dTime = time
