package com.nx.sleep.ui

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory

object Players {
    /** Le flux ADTS de la nuit intégrale n'a pas d'index : la recherche à débit constant permet durée et navigation. */
    @OptIn(UnstableApi::class)
    fun build(context: Context): ExoPlayer {
        val extractors = DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true).setConstantBitrateSeekingAlwaysEnabled(true)
        return ExoPlayer.Builder(context).setMediaSourceFactory(DefaultMediaSourceFactory(context, extractors)).build()
    }
}
