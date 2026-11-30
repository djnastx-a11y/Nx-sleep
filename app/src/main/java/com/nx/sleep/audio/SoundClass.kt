package com.nx.sleep.audio

enum class SoundClass(val label: String) {
    SNORE("Ronflement"),
    BREATHING("Respiration audible"),
    COUGH("Toux"),
    SPEECH("Paroles"),
    AMBIENT("Bruit ambiant"),
    MOVEMENT("Mouvement"),
    UNKNOWN("Son non identifié"),
    IRREGULAR("Irrégularité acoustique");

    companion object {
        fun of(name: String?): SoundClass = entries.firstOrNull { it.name == name } ?: UNKNOWN
        /** Classes que l'utilisateur peut attribuer manuellement à un son. */
        val userAssignable = listOf(SNORE, BREATHING, COUGH, SPEECH, AMBIENT, MOVEMENT, UNKNOWN)
    }
}

/** Intensité relative d'un ronflement, par rapport au bruit de fond de la chambre. */
enum class Intensity(val label: String) {
    LIGHT("Léger"), MODERATE("Modéré"), LOUD("Fort");

    companion object {
        fun fromAboveFloor(db: Double): Intensity = when {
            db < 12 -> LIGHT
            db < 22 -> MODERATE
            else -> LOUD
        }
    }
}
