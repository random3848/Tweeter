package edu.csuci.tweeter.ui.feed

import androidx.annotation.StringRes
import edu.csuci.tweeter.R
import edu.csuci.tweeter.data.PostCategory

/** The string resource for this category's label. */
@get:StringRes
val PostCategory.labelRes: Int
    get() = when (this) {
        PostCategory.BIRDS -> R.string.category_birds
        PostCategory.MAMMALS -> R.string.category_mammals
        PostCategory.REPTILES -> R.string.category_reptiles
        PostCategory.AMPHIBIANS -> R.string.category_amphibians
        PostCategory.FISH -> R.string.category_fish
        PostCategory.INSECTS -> R.string.category_insects
        PostCategory.ARACHNIDS -> R.string.category_arachnids
        PostCategory.MOLLUSKS -> R.string.category_mollusks
        PostCategory.OTHER_ANIMALS -> R.string.category_other_animals
    }
