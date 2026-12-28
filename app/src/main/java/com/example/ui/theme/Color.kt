package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Task Tracker Light Palette (matching web CSS :root)
val NavyPrimary = Color(0xFF0F3D5C)
val NavySecondary = Color(0xFF155A85)
val TrackerBgLight = Color(0xFFF4F7FA)
val TrackerCardLight = Color(0xFFFFFFFF)
val TrackerLineLight = Color(0xFFDBE4EC)
val TrackerTextLight = Color(0xFF1E293B)
val TrackerMutedLight = Color(0xFF64748B)

// Task Tracker Dark Palette (matching web body.dark)
val TrackerBgDark = Color(0xFF0F172A)
val TrackerCardDark = Color(0xFF1E293B)
val TrackerLineDark = Color(0xFF334155)
val TrackerTextDark = Color(0xFFE2E8F0)
val TrackerMutedDark = Color(0xFF94A3B8)

// Semantic Status & Chip Colors
val StatusGreenTextLight = Color(0xFF166534)
val StatusGreenBgLight = Color(0xFFE5F3E8)
val StatusGreenTextDark = Color(0xFF86EFAC)
val StatusGreenBgDark = Color(0xFF14532D)

val StatusAmberTextLight = Color(0xFF92600A)
val StatusAmberBgLight = Color(0xFFFFF4D6)
val StatusAmberTextDark = Color(0xFFFDE68A)
val StatusAmberBgDark = Color(0xFF422006)

val StatusRedTextLight = Color(0xFFB91C1C)
val StatusRedBgLight = Color(0xFFFDE3E1)
val StatusRedTextDark = Color(0xFFFCA5A5)
val StatusRedBgDark = Color(0xFF450A0A)

val StatusBlueTextLight = Color(0xFF1D4ED8)
val StatusBlueBgLight = Color(0xFFE1EDFB)
val StatusBlueTextDark = Color(0xFF93C5FD)
val StatusBlueBgDark = Color(0xFF172554)

val StatusGreyTextLight = Color(0xFF475569)
val StatusGreyBgLight = Color(0xFFE9EDF1)
val StatusGreyTextDark = Color(0xFFCBD5E1)
val StatusGreyBgDark = Color(0xFF334155)

val OverdueRowLight = Color(0xFFFEF2F2)
val OverdueRowDark = Color(0xFF450A0A)

// NovaPad 4-Theme Tokens
data class NovaPalette(
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val raised: Color,
    val border: Color,
    val text: Color,
    val muted: Color,
    val faint: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentText: Color,
    val green: Color,
    val greenSoft: Color,
    val orange: Color,
    val orangeSoft: Color,
    val red: Color,
    val curLine: Color,
    val mark: Color,
    val markActive: Color,
    val tokCom: Color,
    val tokStr: Color,
    val tokNum: Color,
    val tokKey: Color,
    val tokFn: Color,
    val tokLit: Color,
    val tokTag: Color,
    val tokAttr: Color,
    val tokPunc: Color
)

val NovaLightPalette = NovaPalette(
    bg = Color(0xFFFFFFFF),
    surface = Color(0xFFF9F8F7),
    surface2 = Color(0xFFF0EFED),
    raised = Color(0xFFFFFFFF),
    border = Color(0xFFE6E5E3),
    text = Color(0xFF2C2C2B),
    muted = Color(0xFF7D7A75),
    faint = Color(0xFFB4B1AC),
    accent = Color(0xFF2783DE),
    accentSoft = Color(0xFFE5F2FC),
    accentText = Color(0xFF1D6FC0),
    green = Color(0xFF46A171),
    greenSoft = Color(0xFFE8F1EC),
    orange = Color(0xFFD5803B),
    orangeSoft = Color(0xFFFBEBDE),
    red = Color(0xFFE56458),
    curLine = Color(0x0E2783DE),
    mark = Color(0x59E5B239),
    markActive = Color(0x99E58C39),
    tokCom = Color(0xFF9A9891),
    tokStr = Color(0xFF2E7D32),
    tokNum = Color(0xFFB45309),
    tokKey = Color(0xFF7C3AED),
    tokFn = Color(0xFF1D6FC0),
    tokLit = Color(0xFF0F766E),
    tokTag = Color(0xFFC62828),
    tokAttr = Color(0xFFB45309),
    tokPunc = Color(0xFF7D7A75)
)

val NovaDarkPalette = NovaPalette(
    bg = Color(0xFF191919),
    surface = Color(0xFF202020),
    surface2 = Color(0xFF2A2A2A),
    raised = Color(0xFF252525),
    border = Color(0x21FFFFFF),
    text = Color(0xFFEDEDEC),
    muted = Color(0x99FFFFFF),
    faint = Color(0x52FFFFFF),
    accent = Color(0xFF5E9FE8),
    accentSoft = Color(0x245E9FE8),
    accentText = Color(0xFF7FB4EF),
    green = Color(0xFF72BC8F),
    greenSoft = Color(0x1F72BC8F),
    orange = Color(0xFFDE9255),
    orangeSoft = Color(0x1FDE9255),
    red = Color(0xFFE97366),
    curLine = Color(0x0BFFFFFF),
    mark = Color(0x4DEAC26B),
    markActive = Color(0x8CEAC26B),
    tokCom = Color(0xFF7A7A78),
    tokStr = Color(0xFFA5D6A7),
    tokNum = Color(0xFFF2C97D),
    tokKey = Color(0xFFC792EA),
    tokFn = Color(0xFF82AAFF),
    tokLit = Color(0xFF4FB9C9),
    tokTag = Color(0xFFF07178),
    tokAttr = Color(0xFFFFCB6B),
    tokPunc = Color(0x8CFFFFFF)
)

val NovaAmoledPalette = NovaPalette(
    bg = Color(0xFF000000),
    surface = Color(0xFF0A0C10),
    surface2 = Color(0xFF14171F),
    raised = Color(0xFF10131A),
    border = Color(0x20FFFFFF),
    text = Color(0xFFF1F5F9),
    muted = Color(0xFF94A3B8),
    faint = Color(0xFF5A6577),
    accent = Color(0xFF22D3EE),
    accentSoft = Color(0x2422D3EE),
    accentText = Color(0xFF67E8F9),
    green = Color(0xFF4ADE80),
    greenSoft = Color(0x244ADE80),
    orange = Color(0xFFFB923C),
    orangeSoft = Color(0x24FB923C),
    red = Color(0xFFFB7185),
    curLine = Color(0x0CFFFFFF),
    mark = Color(0x4DFACC15),
    markActive = Color(0x8CFB923C),
    tokCom = Color(0xFF64748B),
    tokStr = Color(0xFF86EFAC),
    tokNum = Color(0xFFFDE047),
    tokKey = Color(0xFFC084FC),
    tokFn = Color(0xFF38BDF8),
    tokLit = Color(0xFF2DD4BF),
    tokTag = Color(0xFFFB7185),
    tokAttr = Color(0xFFFDBA74),
    tokPunc = Color(0xFF7F8EA3)
)

val NovaSepiaPalette = NovaPalette(
    bg = Color(0xFFF6F3EB),
    surface = Color(0xFFEFEBE0),
    surface2 = Color(0xFFE7E2D4),
    raised = Color(0xFFFCFAF4),
    border = Color(0xFFDED8C8),
    text = Color(0xFF3A342A),
    muted = Color(0xFF847C6C),
    faint = Color(0xFFB5AD9A),
    accent = Color(0xFF0F766E),
    accentSoft = Color(0xFFDCEBE8),
    accentText = Color(0xFF0B5D57),
    green = Color(0xFF3F6E37),
    greenSoft = Color(0xFFE2ECE0),
    orange = Color(0xFFA05E17),
    orangeSoft = Color(0xFFF5E6D3),
    red = Color(0xFFB03A2E),
    curLine = Color(0x0E0F766E),
    mark = Color(0x47D5803B),
    markActive = Color(0x8CD5803B),
    tokCom = Color(0xFFA39A85),
    tokStr = Color(0xFF3F6E37),
    tokNum = Color(0xFFA05E17),
    tokKey = Color(0xFF8A4A9D),
    tokFn = Color(0xFF155E9C),
    tokLit = Color(0xFF0F766E),
    tokTag = Color(0xFFB03A2E),
    tokAttr = Color(0xFFA05E17),
    tokPunc = Color(0xFF847C6C)
)

val NovaNordPalette = NovaPalette(
    bg = Color(0xFF2E3440),
    surface = Color(0xFF353C4A),
    surface2 = Color(0xFF3B4252),
    raised = Color(0xFF3B4252),
    border = Color(0x21D8DEE9),
    text = Color(0xFFECEFF4),
    muted = Color(0xFFAEB6C5),
    faint = Color(0xFF6A7386),
    accent = Color(0xFF88C0D0),
    accentSoft = Color(0x2488C0D0),
    accentText = Color(0xFF9FD0DE),
    green = Color(0xFFA3BE8C),
    greenSoft = Color(0x22A3BE8C),
    orange = Color(0xFFD08770),
    orangeSoft = Color(0x22D08770),
    red = Color(0xFFBF616A),
    curLine = Color(0x0BECEFF4),
    mark = Color(0x4DEBCB8B),
    markActive = Color(0x8CEBCB8B),
    tokCom = Color(0xFF7B88A1),
    tokStr = Color(0xFFA3BE8C),
    tokNum = Color(0xFFB48EAD),
    tokKey = Color(0xFF81A1C1),
    tokFn = Color(0xFF88C0D0),
    tokLit = Color(0xFFD08770),
    tokTag = Color(0xFFBF616A),
    tokAttr = Color(0xFFEBCB8B),
    tokPunc = Color(0xFFAEB6C5)
)
