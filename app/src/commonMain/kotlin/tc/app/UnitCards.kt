package tc.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.data.GameData
import tc.engine.data.WeaponKind
import tc.engine.i18n.Tr

/*
 * BUILDER-34: what the Builder and the campaign's camp and Quartermaster draw alike: a unit's card and a row of kit. Only the drawing is shared; what a
 * warband may do is the engine's to say.
 */

/** A unit's card: figure, name, [pills], price, a [note], stat line, kit line, abilities, and a [slot] under them for buttons. */
@Composable
internal fun UnitCard(
    modelId: String, name: String, price: String, stat: String, kit: String, abilities: String?, modifier: Modifier = Modifier,
    selected: Boolean = false, onClick: (() -> Unit)? = null, note: String? = null,
    pills: @Composable RowScope.() -> Unit = {}, slot: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().panel(selected).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            UnitFigure(modelId, 44.dp)
            Text(name, color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont, fontSize = 15.sp, modifier = Modifier.weight(1f))
            pills()
            Text(price, color = P.gold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        if (note != null) Text(note, color = P.ash, fontSize = 10.sp)
        Text(stat, color = P.bone, fontSize = 12.sp)
        Text(kit, color = P.ash, fontSize = 11.sp)
        if (abilities != null) Text(abilities, color = P.ash, fontSize = 11.sp)
        slot()
    }
}

/** The heading a piece of kit (or, last but one, an ability) is listed under. */
internal fun kitGroup(data: GameData, id: String): String {
    val bare = id.substringBefore('@')
    val tags = data.weapons[bare]?.tags ?: data.rules[bare]?.tags ?: emptyList()
    return when {
        "GLORY" in tags -> Tr.t("ui.builder.kit.glory")
        bare in data.weapons && "GRENADE" in tags -> Tr.t("ui.builder.kit.grenades")
        data.weapons[bare]?.kind == WeaponKind.RANGED -> Tr.t("ui.builder.kit.ranged")
        bare in data.weapons -> Tr.t("ui.builder.kit.melee")
        "ARMOUR" in tags -> Tr.t("ui.builder.kit.armour")
        "SHIELD" in tags -> Tr.t("ui.builder.kit.shields")
        else -> Tr.t("ui.builder.kit.equipment")
    }
}

/** The headings in the order they are listed. */
internal fun kitGroups(): List<String> = listOf(
    Tr.t("ui.builder.kit.ranged"), Tr.t("ui.builder.kit.melee"), Tr.t("ui.builder.kit.grenades"), Tr.t("ui.builder.kit.armour"), Tr.t("ui.builder.kit.shields"),
    Tr.t("ui.builder.kit.equipment"), Tr.t("ui.builder.kit.glory"),
)

@Composable
internal fun KitHeading(text: String) = Text(text.uppercase(), color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))

/**
 * One row of kit: a [control] in front, the name (greyed when not [ok], with [why]), a line under it, [extra], ⓘ for [infoId]'s card and the price.
 * [priceWidth] null lets a long price take what it needs.
 */
@Composable
internal fun KitRow(
    data: GameData, name: String, infoId: String?, onInfo: (String) -> Unit, price: String, modifier: Modifier = Modifier,
    ok: Boolean = true, why: String? = null, sub: String = "", priceWidth: Dp? = 48.dp,
    control: @Composable () -> Unit = {}, extra: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        control()
        Column(Modifier.weight(1f)) {
            Text(name, color = if (ok) P.bone else P.muted, fontSize = 14.sp)
            if (why != null) Text(why, color = P.ash, fontSize = 12.sp, maxLines = 2)
            if (sub.isNotEmpty()) Text(sub, color = P.ash, fontSize = 10.sp)
        }
        extra()
        if (infoId != null) HoverCard({ ItemRows(data, infoId) }) { IconBtn("ⓘ", { onInfo(infoId) }, size = 32) }
        if (price.isNotEmpty()) Text(price, color = P.gold, fontSize = 13.sp, modifier = if (priceWidth != null) Modifier.width(priceWidth) else Modifier.padding(start = 6.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}
