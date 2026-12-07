package com.khozhijon.chimefall.model

/** Builds the machine for a tune a player wrote. */
object Studio {
    /**
     * The tune must hang round the player. The flat board is a bonus: a tune too tangled for it still
     * gets a machine, with no board bars. Null only if it cannot hang at all.
     */
    fun build(tune: Tune): Machine? {
        if (runCatching { RoomComposer.build(tune) }.isFailure) return null
        return Composer.tryBuild(tune) ?: Machine(tune, emptyList(), emptyList())
    }
}
