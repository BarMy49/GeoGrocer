package io.github.barmy49.geogrocer.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.barmy49.geogrocer.R
import io.github.barmy49.geogrocer.core.StoreProblem
import io.github.barmy49.geogrocer.core.StoreProblem.Kind

/** The language the app is shown in, "en" or "pl". Names from a store file are picked by it. */
@Composable
fun shownLanguage(): String = stringResource(R.string.language_tag).substringBefore('-')

@Composable
fun StoreProblem.text(): String = stringResource(
    when (kind) {
        Kind.NOT_JSON -> R.string.problem_not_json
        Kind.NOT_JSON_NEAR -> R.string.problem_not_json_near
        Kind.NOT_AN_OBJECT -> R.string.problem_not_an_object
        Kind.WRONG_TYPE -> R.string.problem_wrong_type
        Kind.WRONG_TYPE_AT -> R.string.problem_wrong_type_at
        Kind.UNKNOWN_FIELD -> R.string.problem_unknown_field
        Kind.NOT_A_STORE -> R.string.problem_not_a_store
        Kind.NEWER_VERSION -> R.string.problem_newer_version
        Kind.NO_NAME -> R.string.problem_no_name
        Kind.BAD_SCALE -> R.string.problem_bad_scale
        Kind.NO_SECTIONS -> R.string.problem_no_sections
        Kind.SECTION_WITHOUT_ID -> R.string.problem_section_without_id
        Kind.SECTION_ID_REPEATED -> R.string.problem_section_id_repeated
        Kind.SECTION_ID_RESERVED -> R.string.problem_section_id_reserved
        Kind.SECTION_ID_TOO_LONG -> R.string.problem_section_id_too_long
        Kind.UNKNOWN_CATEGORY -> R.string.problem_unknown_category
        Kind.MISSPELT_CATEGORY -> R.string.problem_misspelt_category
        Kind.UNKNOWN_PRODUCT_SECTION -> R.string.problem_unknown_product_section
        Kind.MAP_EMPTY -> R.string.problem_map_empty
        Kind.MAP_TOO_BIG -> R.string.problem_map_too_big
        Kind.MAP_UNKNOWN_SYMBOL -> R.string.problem_map_unknown_symbol
        Kind.MAP_WITHOUT_ENTRANCE -> R.string.problem_map_without_entrance
        Kind.MAP_WITHOUT_CHECKOUT -> R.string.problem_map_without_checkout
        Kind.NO_WAY_THROUGH -> R.string.problem_no_way_through
        Kind.SECTION_NOT_ON_MAP -> R.string.problem_section_not_on_map
        Kind.SECTION_UNREACHABLE -> R.string.problem_section_unreachable
    },
    *args.toTypedArray(),
)
