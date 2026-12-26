// APP-120: the 3D table's Gpu3d.kt in the browser, over Filament's JavaScript API (WebGL 2); WebGpu.kt calls it. Loaded when the 3D table is first opened.
// app/build.gradle.kts puts it in the site's table3d/ and writes Filament's version in it: filament.js and filament.wasm lie in a folder of that name.
const here = new URL('.', import.meta.url), lib = new URL('@FILAMENT@/', here), MATERIALS = ['terrain', 'sprite', 'ghost', 'highlight']

const get = async url => { const r = await fetch(url); if (!r.ok) throw new Error(`${r.status} ${url.pathname}`); return r }
const script = url => new Promise((ok, no) => {
  const s = document.createElement('script'); s.src = url; s.onload = ok; s.onerror = () => { s.remove(); no(new Error(url.pathname)) }; document.head.appendChild(s)
})
/** The colours of a canvas's pixels times their alpha, as Filament wants them. APP-240: most pixels of a sheet are clear or solid and are passed over whole. */
const premultiply = d => {
  const whole = new Uint32Array(d.buffer, d.byteOffset, d.length >> 2)
  for (let n = 0; n < whole.length; n++) {
    const a = whole[n] >>> 24
    if (a === 255 || whole[n] === 0) continue
    for (let k = 4 * n; k < 4 * n + 3; k++) d[k] = d[k] * a / 255 + 0.5
  }
  return d
}

/** APP-240: tells Kotlin's OpenClock how long `work`, a part of opening the table, took. */
let tell
const timed = (part, work) => { const at = performance.now(), r = work(); tell?.(part, performance.now() - at); return r }

let files, started
/** Everything there is to download, once a visit; tried again at the next opening when it failed. */
const download = () => files ??= (async () => {
  const tiles = async () => {
    const bmp = await createImageBitmap(await (await get(new URL('../terrain/terrain.png', here))).blob())
    const x = new OffscreenCanvas(bmp.width, bmp.height).getContext('2d', { willReadFrequently: true }); x.drawImage(bmp, 0, 0)
    return { px: bmp.width, layers: bmp.height / bmp.width, data: timed('stone', () => premultiply(new Uint8Array(x.getImageData(0, 0, bmp.width, bmp.height).data.buffer))) }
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

export async function open(lost, told) {
  tell = told
  const { stone, mats } = await download()
  const F = globalThis.Filament, canvas = document.createElement('canvas')
  // under the page's own canvas (Compose's), which has a hole where the table goes
  canvas.style.cssText = 'position:fixed;z-index:-1;left:0;top:0;width:0;height:0'
  document.body.appendChild(canvas)
  try { return new Table(F, canvas, stone, mats, lost) } catch (e) { canvas.remove(); throw e }
}

/** APP-239: a phone has one graphics chip, and asking for the fast one once made Safari slower (WebKit bug 276959); a computer may have two. */
const powerPreference = matchMedia('(hover: none) and (pointer: coarse)').matches ? 'default' : 'high-performance'

/**
 * APP-240: the shader programs compiled beside the page while the 3D table opens. Filament asks the browser about each program as soon as it has made it (did it
 * link, where are its inputs), and the browser stops the page until that one is compiled: a second in all. So until [done] Filament gets its answers from the
 * shaders' own text, what it sets is kept, and what it draws with a program that is not there yet is left out ([missed]). [settle] looks which are ready,
 * without waiting, and hands them what was kept. Nobody sees those frames: the 2D map still covers the table.
 */
class LateShaders {
  constructor(gl) {
    const real = this.real = WebGL2RenderingContext.prototype, late = this.late = new Map(), texts = new WeakMap(), parts = new WeakMap()
    this.gl = gl; this.parallel = gl.getExtension('KHR_parallel_shader_compile'); this.now = null; this.missed = false
    const own = this.own = {
      shaderSource: (o, text) => { texts.set(o, text); real.shaderSource.call(gl, o, text) },
      getShaderParameter: (o, what) => what === gl.COMPILE_STATUS || what === this.parallel?.COMPLETION_STATUS_KHR || real.getShaderParameter.call(gl, o, what),   // one that failed shows when its program is linked
      attachShader: (p, o) => { parts.set(p, (parts.get(p) ?? '') + (texts.get(o) ?? '')); real.attachShader.call(gl, p, o) },
      linkProgram: p => { late.set(p, { text: parts.get(p) ?? '', blocks: [], bound: [], places: [], values: new Map() }); real.linkProgram.call(gl, p) },
      getProgramParameter: (p, what) => {
        const l = late.get(p)
        if (l && what === gl.LINK_STATUS) return true
        if (l && what === gl.ACTIVE_UNIFORMS) return (l.inputs ??= inputs(l.text)).length
        return real.getProgramParameter.call(gl, p, what)
      },
      getActiveUniform: (p, i) => late.get(p)?.inputs[i] ?? real.getActiveUniform.call(gl, p, i),
      getUniformBlockIndex: (p, name) => {
        const l = late.get(p)
        if (!l) return real.getUniformBlockIndex.call(gl, p, name)
        return new RegExp(`\\buniform\\s+${name}\\s*\\{`).test(l.text) ? l.blocks.push(name) - 1 : gl.INVALID_INDEX
      },
      uniformBlockBinding: (p, i, to) => { const l = late.get(p); if (l) l.bound.push([l.blocks[i], to]); else real.uniformBlockBinding.call(gl, p, i, to) },
      useProgram: p => { this.now = p; if (!late.has(p)) real.useProgram.call(gl, p) },
      deleteProgram: p => { late.delete(p); real.deleteProgram.call(gl, p) },
    }
    for (const draw of ['drawArrays', 'drawElements', 'drawRangeElements', 'drawArraysInstanced', 'drawElementsInstanced'])
      own[draw] = (...a) => { if (late.has(this.now)) this.missed = true; else real[draw].apply(gl, a) }
    Object.assign(gl, own)
    // these stay: Filament keeps the places it was given
    gl.getUniformLocation = (p, name) => { const l = late.get(p); if (!l) return real.getUniformLocation.call(gl, p, name); const at = { of: l, name }; l.places.push(at); return at }
    for (const set of Object.getOwnPropertyNames(real)) if (/^uniform(Matrix)?\d/.test(set)) gl[set] = (at, ...a) => {
      if (!at?.of) return real[set].call(gl, at, ...a)
      if ('real' in at) return real[set].call(gl, at.real, ...a)
      const k = a.findIndex(ArrayBuffer.isView)   // a part of Filament's memory, which changes
      if (k >= 0) a = [...a.slice(0, k), a[k].slice(a[k + 1] ?? 0, a[k + 2] ? a[k + 1] + a[k + 2] : undefined)]
      at.of.values.set(at.name, [set, at, a])
    }
  }
  /** Hands the programs that are ready what was kept for them; how many are still being compiled. A browser that cannot tell finishes one a call, waiting for it. */
  settle() {
    for (const p of [...this.late.keys()]) {
      if (this.parallel && !this.real.getProgramParameter.call(this.gl, p, this.parallel.COMPLETION_STATUS_KHR)) continue
      this.finish(p)
      if (!this.parallel) break
    }
    return this.late.size
  }
  finish(p) {
    const { gl, real } = this, l = this.late.get(p); this.late.delete(p)
    if (!real.getProgramParameter.call(gl, p, gl.LINK_STATUS)) console.error('3D table: a shader failed: ' + real.getProgramInfoLog.call(gl, p))
    for (const [name, to] of l.bound) { const i = real.getUniformBlockIndex.call(gl, p, name); if (i !== gl.INVALID_INDEX) real.uniformBlockBinding.call(gl, p, i, to) }
    for (const at of l.places) at.real = real.getUniformLocation.call(gl, p, at.name)
    if (l.values.size) { real.useProgram.call(gl, p); for (const [set, at, a] of l.values.values()) real[set].call(gl, at.real, ...a) }
    real.useProgram.call(gl, this.late.has(this.now) ? null : this.now)
  }
  /** The table shows: from here on a new program is waited for, so that nothing is ever left out of the picture. */
  done() { for (const p of [...this.late.keys()]) this.finish(p); for (const k in this.own) delete this.gl[k] }
}
/** The inputs outside blocks that a shader's [text] declares, as the browser tells them; those it leaves out as unused have no place later, and setting them does nothing. */
const inputs = text => {
  const kinds = new Map([...text.matchAll(/\bstruct\s+(\w+)\s*\{([^}]*)\}/g)].map(m => [m[1], [...m[2].matchAll(/(\w+)\s*;/g)].map(f => f[1])])), all = new Map()
  for (const [, kind, name, many] of text.matchAll(/^\s*(?:layout\s*\([^)]*\)\s*)?uniform\s+(?:(?:lowp|mediump|highp)\s+)?(\w+)\s+(\w+)\s*(?:\[\s*(\d+)\s*\])?\s*;/gm))
    for (const f of kinds.get(kind)?.map(f => `${name}.${f}`) ?? [name]) all.set(f, { name: many ? f + '[0]' : f, size: Number(many ?? 1), type: 0 })
  return [...all.values()]
}

class Table {
  constructor(F, canvas, stone, mats, lost) {
    if (!canvas.getContext('webgl2', { alpha: false, antialias: false, depth: true, powerPreference })) throw new Error('WebGL 2')
    this.F = F; this.canvas = canvas; this.stone = stone
    this.onLost = e => { e.preventDefault(); if (!this.stopped) lost() }
    canvas.addEventListener('webglcontextlost', this.onLost)
    this.shaders = new LateShaders(canvas.getContext('webgl2'))
    const engine = this.engine = timed('engine', () => F.Engine.create(canvas, { powerPreference }))
    this.entities = F.EntityManager.get(); this.transforms = engine.getTransformManager(); this.lights = engine.getLightManager()
    this.scene = engine.createScene(); this.view = engine.createView(); this.renderer = engine.createRenderer(); this.swap = engine.createSwapChain()
    this.renderer.setClearOptions({ clear: true, clearColor: [0, 0, 0, 1] })   // the picture's padding too, which bloom reads (APP-218)
    this.eye = this.entities.create(); this.camera = engine.createCamera(this.eye)
    this.view.setScene(this.scene); this.view.setCamera(this.camera)
    this.view.setAntiAliasing(F.View$AntiAliasing.FXAA); this.view.setShadowType(F.View$ShadowType.DPCF)
    this.materials = timed('materials', () => mats.map(m => engine.createMaterial(m)))
    const clamp = F.WrapMode.CLAMP_TO_EDGE
    this.samplers = [   // GpuSampler's order
      new F.TextureSampler(F.MinFilter.LINEAR_MIPMAP_LINEAR, F.MagFilter.LINEAR, clamp),
      new F.TextureSampler(F.MinFilter.NEAREST, F.MagFilter.NEAREST, clamp),
      new F.TextureSampler(F.MinFilter.NEAREST_MIPMAP_LINEAR, F.MagFilter.NEAREST, F.WrapMode.REPEAT),
    ]
    this.w = 0; this.h = 0
    this.moved = false; this.ran = -1; this.raf = 0; this.stopped = false; this.closed = false
    this.jobs = []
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
    const px = timed('read', () => {
      for (let i = 0; i < n; i++) x.drawImage(bmp, 0, rows[2 * i] * fh, rows[2 * i + 1] * fw, fh, 0, i * fh, rows[2 * i + 1] * fw, fh)
      return new Uint8Array(x.getImageData(0, 0, w, n * fh).data.buffer)
    })
    timed('premultiply', () => premultiply(px))
    return timed('send', () => this.picture(px, w, n * fh, 0, false))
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
  bloom(enabled, strength, levels) { this.view.setBloomOptions({ enabled, strength, threshold: true, levels }) }
  vignette(midPoint, feather, roundness, r, g, b) { this.view.setVignetteOptions({ enabled: true, midPoint, feather, roundness, color: [r, g, b, 1] }) }
  fog(density, maximumOpacity, r, g, b, height, heightFalloff, distance) { this.view.setFogOptions({ enabled: true, density, maximumOpacity, color: [r, g, b], height, heightFalloff, distance }) }
  occlusion(enabled, radius, intensity, power) { this.view.setAmbientOcclusionOptions({ enabled, radius, intensity, power }) }
  resolution(scale) {   // unlike the others, this one wants every field
    const v = this.view
    v.setDynamicResolutionOptions(v.setDynamicResolutionOptionsDefaults({ enabled: scale !== 1, homogeneousScaling: true, minScale: [scale, scale], maxScale: [scale, scale] }))
  }

  // ---- the camera and the frames
  lens(fov, aspect, near, far) { this.camera.setProjectionFov(fov, aspect, near, far, this.F.Camera$Fov.VERTICAL); this.turned() }
  look(...a) { this.camera.lookAt(a.slice(0, 3), a.slice(3), [0, 1, 0]); this.turned() }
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
      if (this.moved && !this.stopped && this.w && this.asked !== this.ran) this.draw()   // a frame just refused waits for the next refresh
    }
    this.raf = requestAnimationFrame(this.tick)
  }
  /**
   * Filament advises to skip a frame when the one before is not finished on the graphics card. APP-239: that came for a third of the frames on a Samsung, and as
   * often on a fast card, with the smallest picture too: in a browser it tells how late the news comes, not how busy the card is. So the frame is drawn; a
   * browser whose card really is behind asks for fewer frames itself. Only while `skips` is on is the advice taken: false, and the frame is not drawn.
   * APP-240: false too while the table opens and some of its shaders are not compiled yet.
   */
  draw(force) {
    if (this.shaders?.settle()) return false
    const began = performance.now()
    this.asked = document.timeline.currentTime
    const late = !this.renderer.beginFrame(this.swap), ok = !late || !this.skips || !!force
    if (ok) { this.renderer.renderView(this.view); this.renderer.endFrame(); this.moved = false }
    this.engine.execute()
    const n = this.notes
    if (n) { n[1] += performance.now() - began; if (late) n[0]++; if (ok && (n.length === 2 || n[n.length - 1] !== this.asked)) n.push(this.asked) }
    if (this.shaders?.missed) { this.shaders.missed = false; return false }
    return ok
  }
  /** APP-240: whether the graphics card has done all it was asked up to the first call; asked again each frame, without waiting. */
  caughtUp() {
    const gl = this.engine.context
    if (!this.fence) { this.engine.execute(); this.fence = gl.fenceSync(gl.SYNC_GPU_COMMANDS_COMPLETE, 0); gl.flush(); return false }
    return gl.isContextLost() || gl.getSyncParameter(this.fence, gl.SYNC_STATUS) === gl.SIGNALED
  }
  /** APP-240: the table shows for the first time. */
  opened() { this.shaders?.done(); this.shaders = null }
  /** APP-240: [job] in a turn of its own after a frame, one a frame, in the order they came; none after [stop]. */
  soon(job) { this.jobs.push(job); this.turn() }
  turn() {
    if (this.busy || this.stopped || !this.jobs.length) return
    this.busy = true
    requestAnimationFrame(() => setTimeout(() => {
      this.busy = false
      if (this.stopped) return
      try { this.jobs.shift()() } finally { this.turn() }
    }))
  }

  // ---- APP-239: "Time the 3D table"
  sunShadow(on) { this.lit(this.sunlight, i => this.lights.setShadowCaster(i, on)); this.moved = true }
  /** Everything of the page but the table is hidden while `on` is false: the browser then has nothing to lay over it. */
  layer(on) { for (const e of document.body.children) if (e !== this.canvas) e.style.visibility = on ? '' : 'hidden' }
  skipping(on) { this.skips = on }
  watch() { this.notes = [0, 0] }
  seen() { const n = this.notes ?? [0, 0]; this.notes = null; return new Float64Array(n) }

  /** "NVIDIA GeForce RTX 3060 Laptop GPU" out of "ANGLE (NVIDIA, NVIDIA GeForce RTX 3060 Laptop GPU (0x00002560) Direct3D11 vs_5_0 ps_5_0, D3D11)". */
  card() {
    const gl = this.engine.context, all = String(gl.getParameter(gl.getExtension('WEBGL_debug_renderer_info')?.UNMASKED_RENDERER_WEBGL ?? gl.RENDERER))
    return (/^ANGLE \([^,]*, (.*), [^,]*\)$/.exec(all)?.[1] ?? all).replace(/ \(0x.*| Direct3D.*/, '')
  }

  stop() { this.layer(true); this.skips = false; this.stopped = true; this.jobs = []; if (this.raf) cancelAnimationFrame(this.raf); this.raf = 0 }
  close() {
    if (this.closed) return
    this.closed = true; this.stop()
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
}
