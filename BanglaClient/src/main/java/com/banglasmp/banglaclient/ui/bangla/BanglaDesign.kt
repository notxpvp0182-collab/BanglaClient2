@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.banglasmp.banglaclient.ui.bangla

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.banglasmp.banglaclient.R

private fun weight(w: Int) = Font(R.font.montserrat, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

/** Montserrat (SIL OFL) */
val Heading = FontFamily(weight(400), weight(600), weight(700), weight(800))
