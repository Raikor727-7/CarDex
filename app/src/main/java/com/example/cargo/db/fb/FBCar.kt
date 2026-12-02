package com.example.cargo.db.fb

import com.example.cargo.model.Car
import com.example.cargo.model.Rarity

/** Documento de catalogo_carros/{slug}. O slug (id do documento) é preenchido pelo FBDatabase. */
class FBCar {
    var id: String? = null
    var name: String? = null
    var brandId: String? = null
    var rarity: String? = null
    var points: Long? = null
    var generation: String? = null
    var yearStart: Long? = null
    var yearEnd: Long? = null
    var aliases: List<String>? = null
    var active: Boolean? = null

    fun toCar(): Car {
        val carRarity = Rarity.from(rarity)
        return Car(
            id = id!!,
            name = name ?: id!!,
            brandId = brandId ?: "desconhecida",
            rarity = carRarity,
            points = points?.toInt() ?: carRarity.points,
            generation = generation,
            yearStart = yearStart?.toInt(),
            yearEnd = yearEnd?.toInt(),
            aliases = aliases.orEmpty()
        )
    }
}
