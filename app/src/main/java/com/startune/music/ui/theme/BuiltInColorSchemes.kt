package com.startune.music.ui.theme

import com.startune.music.data.preferences.AppColorScheme
import com.startune.music.data.preferences.ColorRoleKeys
import com.startune.music.data.preferences.SchemeRoles

/**
 * Built-in color schemes grounded in each theme's official palette and UI
 * usage guidelines, with explicit official surface container ramps,
 * foreground/secondary text hierarchies, borders, and on-accent colors.
 *
 * Official sources:
 * - Nord: nordtheme.com/docs/colors-and-palettes (Polar Night, Snow Storm, Frost, Aurora)
 * - Catppuccin: github.com/catppuccin/catppuccin (docs/style-guide.md, Mocha & Latte)
 * - Dracula: draculatheme.com/spec & github.com/dracula/dracula-theme (Dracula Classic & Alucard Classic)
 * - Gruvbox: github.com/morhetz/gruvbox-contrib/blob/master/color.table (Dark & Light Medium)
 * - Tokyo Night: github.com/folke/tokyonight.nvim (Night & Day)
 * - Solarized: ethanschoonover.com/solarized (Canonical 16-color CIELAB Dark & Light)
 * - Everforest: github.com/sainnhe/everforest/blob/master/palette.md (Dark Medium & Light Medium)
 * - Ayu: github.com/ayu-theme/ayu-colors (Ayu Dark & Ayu Light)
 */
object BuiltInColorSchemes {
    val nord = AppColorScheme(
        id = "nord",
        name = "Nord",
        light = SchemeRoles(
            // Official Snow Storm (nord6/5/4) surfaces + Frost nord10 primary for crisp bright-ambiance contrast
            primary = "#5E81AC",
            secondary = "#81A1C1",
            tertiary = "#8FBCBB",
            background = "#ECEFF4",
            surface = "#E5E9F0",
            error = "#BF616A",
            overrides = mapOf(
                ColorRoleKeys.ON_PRIMARY to "#ECEFF4",
                ColorRoleKeys.ON_SURFACE to "#2E3440",
                ColorRoleKeys.ON_BACKGROUND to "#2E3440",
                ColorRoleKeys.ON_SURFACE_VARIANT to "#4C566A",
                ColorRoleKeys.OUTLINE to "#D8DEE9",
                ColorRoleKeys.SURFACE_CONTAINER_LOWEST to "#F5F7FA",
                ColorRoleKeys.SURFACE_CONTAINER_LOW to "#E5E9F0",
                ColorRoleKeys.SURFACE_CONTAINER to "#DFE5EF",
                ColorRoleKeys.SURFACE_CONTAINER_HIGH to "#D8DEE9",
                ColorRoleKeys.SURFACE_CONTAINER_HIGHEST to "#CBD3E1"
            ),
            rainbow = listOf("#BF616A", "#D08770", "#EBCB8B", "#BDCA7D", "#A3BE8C", "#967DCA", "#B48EAD", "#CA7DA3")
        ),
        dark = SchemeRoles(
            // Official Polar Night (nord0..nord3) + Snow Storm (nord6/nord4) + Frost (nord8/nord9/nord7)
            primary = "#88C0D0",
            secondary = "#81A1C1",
            tertiary = "#8FBCBB",
            background = "#2E3440",
            surface = "#3B4252",
            error = "#BF616A",
            overrides = mapOf(
                ColorRoleKeys.ON_PRIMARY to "#2E3440",
                ColorRoleKeys.ON_SURFACE to "#ECEFF4",
                ColorRoleKeys.ON_BACKGROUND to "#ECEFF4",
                ColorRoleKeys.ON_SURFACE_VARIANT to "#D8DEE9",
                ColorRoleKeys.OUTLINE to "#4C566A",
                ColorRoleKeys.SURFACE_CONTAINER_LOWEST to "#272C36",
                ColorRoleKeys.SURFACE_CONTAINER_LOW to "#333A47",
                ColorRoleKeys.SURFACE_CONTAINER to "#3B4252",
                ColorRoleKeys.SURFACE_CONTAINER_HIGH to "#434C5E",
                ColorRoleKeys.SURFACE_CONTAINER_HIGHEST to "#4C566A"
            ),
            rainbow = listOf("#BF616A", "#D08770", "#EBCB8B", "#BDCA7D", "#A3BE8C", "#967DCA", "#B48EAD", "#CA7DA3")
        )
    )

    val catppuccin = AppColorScheme(
        id = "catppuccin",
        name = "Catppuccin",
        light = SchemeRoles(
            // Official Catppuccin Latte: Base #EFF1F5, Mantle #E6E9EF, Crust #DCE0E8, Surface0 #CCD0DA, Surface1 #BCC0CC
            primary = "#8839EF",
            secondary = "#1E66F5",
            tertiary = "#EA76CB",
            background = "#EFF1F5",
            surface = "#E6E9EF",
            error = "#D20F39",
            overrides = mapOf(
                ColorRoleKeys.ON_PRIMARY to "#EFF1F5",
                ColorRoleKeys.ON_SURFACE to "#4C4F69",
                ColorRoleKeys.ON_BACKGROUND to "#4C4F69",
                ColorRoleKeys.ON_SURFACE_VARIANT to "#6C6F85",
                ColorRoleKeys.OUTLINE to "#9CA0B0",
                ColorRoleKeys.SURFACE_CONTAINER_LOWEST to "#F7F8FA",
                ColorRoleKeys.SURFACE_CONTAINER_LOW to "#E6E9EF",
                ColorRoleKeys.SURFACE_CONTAINER to "#DCE0E8",
                ColorRoleKeys.SURFACE_CONTAINER_HIGH to "#CCD0DA",
                ColorRoleKeys.SURFACE_CONTAINER_HIGHEST to "#BCC0CC"
            ),
            rainbow = listOf("#D20F39", "#FE640B", "#DF8E1D", "#40A02B", "#179299", "#1E66F5", "#8839EF", "#EA76CB")
        ),
        dark = SchemeRoles(
            // Official Catppuccin Mocha: Crust #11111B, Mantle #181825, Base #1E1E2E, Surface0 #313244, Surface1 #45475A, Surface2 #585B70
            primary = "#CBA6F7",
            secondary = "#89B4FA",
            tertiary = "#F5C2E7",
            background = "#1E1E2E",
            surface = "#313244",
            error = "#F38BA8",
            overrides = mapOf(
                ColorRoleKeys.ON_PRIMARY to "#11111B",
                ColorRoleKeys.ON_SURFACE to "#CDD6F4",
                ColorRoleKeys.ON_BACKGROUND to "#CDD6F4",
                ColorRoleKeys.ON_SURFACE_VARIANT to "#A6ADC8",
                ColorRoleKeys.OUTLINE to "#6C7086",
                ColorRoleKeys.SURFACE_CONTAINER_LOWEST to "#11111B",
                ColorRoleKeys.SURFACE_CONTAINER_LOW to "#27283A",
                ColorRoleKeys.SURFACE_CONTAINER to "#313244",
                ColorRoleKeys.SURFACE_CONTAINER_HIGH to "#45475A",
                ColorRoleKeys.SURFACE_CONTAINER_HIGHEST to "#585B70"
            ),
            rainbow = listOf("#F38BA8", "#FAB387", "#F9E2AF", "#A6E3A1", "#94E2D5", "#89B4FA", "#CBA6F7", "#F5C2E7")
        )
    )

    val dracula = AppColorScheme(
        id = "dracula",
        name = "Dracula",
        light = SchemeRoles(
            // Official Alucard Classic: Background #FFFBEB, Selection #CFCFDE, Foreground #1F1F1F, Comment #6C664B
            primary = "#644AC9",
            secondary = "#A3144D",
            tertiary = "#036A96",
            background = "#FFFBEB",
            surface = "#F5F0DC",
            error = "#CB3A2A",
            overrides = mapOf(
                ColorRoleKeys.ON_PRIMARY to "#FFFBEB",
                ColorRoleKeys.ON_SURFACE to "#1F1F1F",
                ColorRoleKeys.ON_BACKGROUND to "#1F1F1F",
                ColorRoleKeys.ON_SURFACE_VARIANT to "#6C664B",
                ColorRoleKeys.OUTLINE to "#CFCFDE",
                ColorRoleKeys.SURFACE_CONTAINER_LOWEST to "#FFFDF5",
                ColorRoleKeys.SURFACE_CONTAINER_LOW to "#F7F3E0",
                ColorRoleKeys.SURFACE_CONTAINER to "#EFEAD5",
                ColorRoleKeys.SURFACE_CONTAINER_HIGH to "#E4DFCA",
                ColorRoleKeys.SURFACE_CONTAINER_HIGHEST to "#CFCFDE"
            ),
            rainbow = listOf("#CB3A2A", "#A34D14", "#846E15", "#14710A", "#036A96", "#644AC9", "#A3144D", "#6C664B")
        ),
        dark = SchemeRoles(
            // Official Dracula Classic: Background #282A36, Selection #44475A, Foreground #F8F8F2, Comment #6272A4
            primary = "#BD93F9",
            secondary = "#FF79C6",
            tertiary = "#8BE9FD",
            background = "#282A36",
            surface = "#343746",
            error = "#FF5555",
            overrides = mapOf(
                ColorRoleKeys.ON_PRIMARY to "#282A36",
                ColorRoleKeys.ON_SURFACE to "#F8F8F2",
                ColorRoleKeys.ON_BACKGROUND to "#F8F8F2",
                ColorRoleKeys.ON_SURFACE_VARIANT to "#9EA8D1",
                ColorRoleKeys.OUTLINE to "#6272A4",
                ColorRoleKeys.SURFACE_CONTAINER_LOWEST to "#21222C",
                ColorRoleKeys.SURFACE_CONTAINER_LOW to "#303341",
                ColorRoleKeys.SURFACE_CONTAINER to "#383B4C",
                ColorRoleKeys.SURFACE_CONTAINER_HIGH to "#44475A",
                ColorRoleKeys.SURFACE_CONTAINER_HIGHEST to "#51556B"
            ),
            rainbow = listOf("#8BE9FD", "#50FA7B", "#FFB86C", "#FF79C6", "#BD93F9", "#FF5555", "#F1FA8C", "#6272A4")
        )
    )

    val gruvbox = AppColorScheme(
        id = "gruvbox",
        name = "Gruvbox",
        light = SchemeRoles(
            // Official Gruvbox Light Medium: bg0 #FBF1C7, light0_soft #F2E5BC, bg1 #EBDBB2, bg2 #D5C4A1, bg3 #BDAE93
            primary = "#B57614",
            secondary = "#076678",
            tertiary = "#8F3F71",
            background = "#FBF1C7",
            surface = "#EBDBB2",
            error = "#9D0006",
            overrides = mapOf(
                ColorRoleKeys.ON_PRIMARY to "#FBF1C7",
                ColorRoleKeys.ON_SURFACE to "#3C3836",
                ColorRoleKeys.ON_BACKGROUND to "#3C3836",
                ColorRoleKeys.ON_SURFACE_VARIANT to "#7C6F64",
                ColorRoleKeys.OUTLINE to "#D5C4A1",
                ColorRoleKeys.SURFACE_CONTAINER_LOWEST to "#F9F5D7",
                ColorRoleKeys.SURFACE_CONTAINER_LOW to "#F2E5BC",
                ColorRoleKeys.SURFACE_CONTAINER to "#EBDBB2",
                ColorRoleKeys.SURFACE_CONTAINER_HIGH to "#D5C4A1",
                ColorRoleKeys.SURFACE_CONTAINER_HIGHEST to "#BDAE93"
            ),
            rainbow = listOf("#CC241D", "#98971A", "#D79921", "#458588", "#B16286", "#689D6A", "#D65D0E", "#7C6F64")
        ),
        dark = SchemeRoles(
            // Official Gruvbox Dark Medium: dark0_hard #1D2021, bg0 #282828, dark0_soft #32302F, bg1 #3C3836, bg2 #504945, bg3 #665C54
            primary = "#FABD2F",
            secondary = "#83A598",
            tertiary = "#D3869B",
            background = "#282828",
            surface = "#3C3836",
            error = "#FB4934",
            overrides = mapOf(
                ColorRoleKeys.ON_PRIMARY to "#282828",
                ColorRoleKeys.ON_SURFACE to "#EBDBB2",
                ColorRoleKeys.ON_BACKGROUND to "#EBDBB2",
                ColorRoleKeys.ON_SURFACE_VARIANT to "#A89984",
                ColorRoleKeys.OUTLINE to "#665C54",
                ColorRoleKeys.SURFACE_CONTAINER_LOWEST to "#1D2021",
                ColorRoleKeys.SURFACE_CONTAINER_LOW to "#32302F",
                ColorRoleKeys.SURFACE_CONTAINER to "#3C3836",
                ColorRoleKeys.SURFACE_CONTAINER_HIGH to "#504945",
                ColorRoleKeys.SURFACE_CONTAINER_HIGHEST to "#665C54"
            ),
            rainbow = listOf("#FB4934", "#B8BB26", "#FABD2F", "#83A598", "#D3869B", "#8EC07C", "#FE8019", "#928374")
        )
    )

    val tokyo = AppColorScheme(
        id = "tokyo",
        name = "Tokyo Night",
        light = SchemeRoles(
            // Official Tokyo Night Day (folke/tokyonight.nvim): bg #E1E2E7, bg_float #D0D5E3, bg_highlight #C4C8DA, bg_visual #B7C1E3
            primary = "#2E7DE9",
            secondary = "#9854F1",
            tertiary = "#007197",
            background = "#E1E2E7",
            surface = "#D0D5E3",
            error = "#F52A65",
            overrides = mapOf(
                ColorRoleKeys.ON_PRIMARY to "#FFFFFF",
                ColorRoleKeys.ON_SURFACE to "#343B58",
                ColorRoleKeys.ON_BACKGROUND to "#343B58",
                ColorRoleKeys.ON_SURFACE_VARIANT to "#6172B0",
                ColorRoleKeys.OUTLINE to "#A8AECB",
                ColorRoleKeys.SURFACE_CONTAINER_LOWEST to "#ECEEF2",
                ColorRoleKeys.SURFACE_CONTAINER_LOW to "#D8DBE6",
                ColorRoleKeys.SURFACE_CONTAINER to "#D0D5E3",
                ColorRoleKeys.SURFACE_CONTAINER_HIGH to "#C4C8DA",
                ColorRoleKeys.SURFACE_CONTAINER_HIGHEST to "#B7C1E3"
            ),
            rainbow = listOf("#2E7DE9", "#007197", "#587539", "#9854F1", "#B15C00", "#F52A65", "#8C6C3E", "#7847BD")
        ),
        dark = SchemeRoles(
            // Official Tokyo Night: bg_dark #16161E, bg #1A1B26, storm #24283B, bg_highlight #292E42, terminal_black #414868
            primary = "#7AA2F7",
            secondary = "#BB9AF7",
            tertiary = "#7DCFFF",
            background = "#1A1B26",
            surface = "#24283B",
            error = "#F7768E",
            overrides = mapOf(
                ColorRoleKeys.ON_PRIMARY to "#15161E",
                ColorRoleKeys.ON_SURFACE to "#C0CAF5",
                ColorRoleKeys.ON_BACKGROUND to "#C0CAF5",
                ColorRoleKeys.ON_SURFACE_VARIANT to "#A9B1D6",
                ColorRoleKeys.OUTLINE to "#3B4261",
                ColorRoleKeys.SURFACE_CONTAINER_LOWEST to "#16161E",
                ColorRoleKeys.SURFACE_CONTAINER_LOW to "#202333",
                ColorRoleKeys.SURFACE_CONTAINER to "#24283B",
                ColorRoleKeys.SURFACE_CONTAINER_HIGH to "#292E42",
                ColorRoleKeys.SURFACE_CONTAINER_HIGHEST to "#414868"
            ),
            rainbow = listOf("#7AA2F7", "#7DCFFF", "#9ECE6A", "#BB9AF7", "#FF9E64", "#F7768E", "#E0AF68", "#9D7CD8")
        )
    )

    val solarized = AppColorScheme(
        id = "solarized",
        name = "Solarized",
        light = SchemeRoles(
            // Official Solarized Light: base3 #FDF6E3, base2 #EEE8D5, base01 #586E75 (emphasized), base00 #657B83 (body), base1 #93A1A1
            primary = "#268BD2",
            secondary = "#6C71C4",
            tertiary = "#2AA198",
            background = "#FDF6E3",
            surface = "#EEE8D5",
            error = "#DC322F",
            overrides = mapOf(
                ColorRoleKeys.ON_PRIMARY to "#FDF6E3",
                ColorRoleKeys.ON_SURFACE to "#586E75",
                ColorRoleKeys.ON_BACKGROUND to "#586E75",
                ColorRoleKeys.ON_SURFACE_VARIANT to "#657B83",
                ColorRoleKeys.OUTLINE to "#93A1A1",
                ColorRoleKeys.SURFACE_CONTAINER_LOWEST to "#FFFBF0",
                ColorRoleKeys.SURFACE_CONTAINER_LOW to "#F5EEDB",
                ColorRoleKeys.SURFACE_CONTAINER to "#EEE8D5",
                ColorRoleKeys.SURFACE_CONTAINER_HIGH to "#E4DEC9",
                ColorRoleKeys.SURFACE_CONTAINER_HIGHEST to "#D9D2BC"
            ),
            rainbow = listOf("#B58900", "#CB4B16", "#DC322F", "#D33682", "#6C71C4", "#268BD2", "#2AA198", "#859900")
        ),
        dark = SchemeRoles(
            // Official Solarized Dark: base03 #002B36, base02 #073642, base1 #93A1A1 (emphasized), base0 #839496 (body), base01 #586E75
            primary = "#268BD2",
            secondary = "#6C71C4",
            tertiary = "#2AA198",
            background = "#002B36",
            surface = "#073642",
            error = "#DC322F",
            overrides = mapOf(
                ColorRoleKeys.ON_PRIMARY to "#FDF6E3",
                ColorRoleKeys.ON_SURFACE to "#93A1A1",
                ColorRoleKeys.ON_BACKGROUND to "#93A1A1",
                ColorRoleKeys.ON_SURFACE_VARIANT to "#839496",
                ColorRoleKeys.OUTLINE to "#586E75",
                ColorRoleKeys.SURFACE_CONTAINER_LOWEST to "#00212B",
                ColorRoleKeys.SURFACE_CONTAINER_LOW to "#073642",
                ColorRoleKeys.SURFACE_CONTAINER to "#0D3F4C",
                ColorRoleKeys.SURFACE_CONTAINER_HIGH to "#144A58",
                ColorRoleKeys.SURFACE_CONTAINER_HIGHEST to "#1C5665"
            ),
            rainbow = listOf("#B58900", "#CB4B16", "#DC322F", "#D33682", "#6C71C4", "#268BD2", "#2AA198", "#859900")
        )
    )

    val everforest = AppColorScheme(
        id = "everforest",
        name = "Everforest",
        light = SchemeRoles(
            // Official Everforest Light Medium: bg0 #FDF6E3, bg1 #F4F0D9, bg2 #EFEBD4, bg3 #E6E2CC, bg4 #E0DCC7, fg #5C6A72, grey2 #708089
            primary = "#8DA101",
            secondary = "#35A77C",
            tertiary = "#3A94C5",
            background = "#FDF6E3",
            surface = "#F4F0D9",
            error = "#F85552",
            overrides = mapOf(
                ColorRoleKeys.ON_PRIMARY to "#FDF6E3",
                ColorRoleKeys.ON_SURFACE to "#5C6A72",
                ColorRoleKeys.ON_BACKGROUND to "#5C6A72",
                ColorRoleKeys.ON_SURFACE_VARIANT to "#708089",
                ColorRoleKeys.OUTLINE to "#BDC3AF",
                ColorRoleKeys.SURFACE_CONTAINER_LOWEST to "#FFFBEF",
                ColorRoleKeys.SURFACE_CONTAINER_LOW to "#F4F0D9",
                ColorRoleKeys.SURFACE_CONTAINER to "#EFEBD4",
                ColorRoleKeys.SURFACE_CONTAINER_HIGH to "#E6E2CC",
                ColorRoleKeys.SURFACE_CONTAINER_HIGHEST to "#E0DCC7"
            ),
            rainbow = listOf("#F85552", "#F57D26", "#DFA000", "#8DA101", "#35A77C", "#3A94C5", "#DF69BA", "#5C6A72")
        ),
        dark = SchemeRoles(
            // Official Everforest Dark Medium: bg_dim #232A2E, bg0 #2D353B, bg1 #343F44, bg2 #3D484D, bg3 #475258, bg4 #4F585E, fg #D3C6AA
            primary = "#A7C080",
            secondary = "#83C092",
            tertiary = "#7FBBB3",
            background = "#2D353B",
            surface = "#343F44",
            error = "#E67E80",
            overrides = mapOf(
                ColorRoleKeys.ON_PRIMARY to "#2D353B",
                ColorRoleKeys.ON_SURFACE to "#D3C6AA",
                ColorRoleKeys.ON_BACKGROUND to "#D3C6AA",
                ColorRoleKeys.ON_SURFACE_VARIANT to "#9DA9A0",
                ColorRoleKeys.OUTLINE to "#56635F",
                ColorRoleKeys.SURFACE_CONTAINER_LOWEST to "#232A2E",
                ColorRoleKeys.SURFACE_CONTAINER_LOW to "#343F44",
                ColorRoleKeys.SURFACE_CONTAINER to "#3D484D",
                ColorRoleKeys.SURFACE_CONTAINER_HIGH to "#475258",
                ColorRoleKeys.SURFACE_CONTAINER_HIGHEST to "#4F585E"
            ),
            rainbow = listOf("#E67E80", "#E69875", "#DBBC7F", "#A7C080", "#83C092", "#7FBBB3", "#D699B6", "#7A8478")
        )
    )

    val ayu = AppColorScheme(
        id = "ayu",
        name = "Ayu",
        light = SchemeRoles(
            // Official Ayu Light: editor.bg #FCFCFC, ui.panel #F3F4F5, editor.fg #5C6166, accent #FF9940, tag #399EE6, string #86B300
            primary = "#FF9940",
            secondary = "#399EE6",
            tertiary = "#86B300",
            background = "#FCFCFC",
            surface = "#F3F4F5",
            error = "#F07171",
            overrides = mapOf(
                ColorRoleKeys.ON_PRIMARY to "#24272B",
                ColorRoleKeys.ON_SURFACE to "#5C6166",
                ColorRoleKeys.ON_BACKGROUND to "#5C6166",
                ColorRoleKeys.ON_SURFACE_VARIANT to "#828C99",
                ColorRoleKeys.OUTLINE to "#D2D4D6",
                ColorRoleKeys.SURFACE_CONTAINER_LOWEST to "#FFFFFF",
                ColorRoleKeys.SURFACE_CONTAINER_LOW to "#F5F6F7",
                ColorRoleKeys.SURFACE_CONTAINER to "#EEF0F2",
                ColorRoleKeys.SURFACE_CONTAINER_HIGH to "#E6E8EB",
                ColorRoleKeys.SURFACE_CONTAINER_HIGHEST to "#DCE0E4"
            ),
            rainbow = listOf("#F07171", "#FA8D3E", "#F2AE49", "#86B300", "#4CBF99", "#399EE6", "#A37ACC", "#ED9366")
        ),
        dark = SchemeRoles(
            // Official Ayu Dark: ui.bg #0B0E14, editor.bg #0D1017, ui.line #131721, editor.fg #BFBDB6, accent #E6B450, tag #59C2FF, string #AAD94C
            primary = "#E6B450",
            secondary = "#59C2FF",
            tertiary = "#AAD94C",
            background = "#0D1017",
            surface = "#131721",
            error = "#D95757",
            overrides = mapOf(
                ColorRoleKeys.ON_PRIMARY to "#0D1017",
                ColorRoleKeys.ON_SURFACE to "#BFBDB6",
                ColorRoleKeys.ON_BACKGROUND to "#BFBDB6",
                ColorRoleKeys.ON_SURFACE_VARIANT to "#8A9199",
                ColorRoleKeys.OUTLINE to "#2D3640",
                ColorRoleKeys.SURFACE_CONTAINER_LOWEST to "#0B0E14",
                ColorRoleKeys.SURFACE_CONTAINER_LOW to "#131721",
                ColorRoleKeys.SURFACE_CONTAINER to "#191F2C",
                ColorRoleKeys.SURFACE_CONTAINER_HIGH to "#212838",
                ColorRoleKeys.SURFACE_CONTAINER_HIGHEST to "#2A3245"
            ),
            rainbow = listOf("#F07178", "#FF8F40", "#E6B450", "#AAD94C", "#95E6CB", "#59C2FF", "#D2A6FF", "#F29668")
        )
    )

    val all: List<AppColorScheme> = listOf(
        nord, catppuccin, dracula, gruvbox, tokyo, solarized, everforest, ayu
    )

    fun find(id: String): AppColorScheme? = all.firstOrNull { it.id == id }
}
