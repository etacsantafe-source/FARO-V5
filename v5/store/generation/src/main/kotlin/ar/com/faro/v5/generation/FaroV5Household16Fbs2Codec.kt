package ar.com.faro.v5.generation

import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.owner.household.api.HouseholdNeedQuantity
import ar.com.faro.v5.owner.household.api.HouseholdNeedUnit
import ar.com.faro.v5.owner.household.api.HouseholdRecipe
import ar.com.faro.v5.owner.household.api.HouseholdRecipeId
import ar.com.faro.v5.owner.household.api.HouseholdRecipeIngredient
import ar.com.faro.v5.owner.household.api.HouseholdRecipeSourceRef
import ar.com.faro.v5.owner.household.api.HouseholdRecipeStockItemRef
import ar.com.faro.v5.owner.household.api.preview
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.security.MessageDigest

internal enum class KitchenRecipeChange { SAVE, DELETE }
internal enum class KitchenMealChange { PLAN, CANCEL }
internal enum class KitchenPreparationChange { PREPARED, UNDO }
internal enum class KitchenFoodChange { CONFIRM_LEFTOVER, USE, UNDO }

internal data class KitchenRecipeRow(
    val eventRef: String, val recipeRef: String, val principal: String, val revision: Long,
    val type: KitchenRecipeChange, val title: String?, val baseServings: Int?, val transactionRef: String,
)

internal data class KitchenIngredientRow(
    val recipeEventRef: String, val principal: String, val line: Int, val stockItemRef: String,
    val unit: HouseholdNeedUnit, val thousandths: Int, val sourceRef: String?,
)

internal data class KitchenMealRow(
    val eventRef: String, val mealRef: String, val principal: String, val revision: Long,
    val type: KitchenMealChange, val recipeEventRef: String, val day: Long, val servings: Int,
    val transactionRef: String,
)

internal data class KitchenPreparationRow(
    val eventRef: String, val principal: String, val type: KitchenPreparationChange,
    val recipeEventRef: String, val mealEventRef: String?, val originRef: String?,
    val servings: Int, val transactionRef: String,
)

internal data class KitchenConsumptionLink(
    val stockEventRef: String, val preparationEventRef: String, val principal: String,
    val type: KitchenPreparationChange,
)

internal data class KitchenPreparedFoodRow(
    val eventRef: String, val preparationEventRef: String, val principal: String,
    val type: KitchenFoodChange, val originRef: String?, val unit: HouseholdNeedUnit,
    val thousandths: Int, val revision: Long, val transactionRef: String,
)

internal data class Household16KitchenBackupRows(
    val recipes: List<KitchenRecipeRow> = emptyList(),
    val ingredients: List<KitchenIngredientRow> = emptyList(),
    val meals: List<KitchenMealRow> = emptyList(),
    val preparations: List<KitchenPreparationRow> = emptyList(),
    val consumptionLinks: List<KitchenConsumptionLink> = emptyList(),
    val preparedFood: List<KitchenPreparedFoodRow> = emptyList(),
)

internal data class FaroV5Household16Fbs2Snapshot(
    val base: FaroV5Household15Fbs2Snapshot,
    val sourceSequence: Long,
    val kitchen: Household16KitchenBackupRows,
) {
    internal val fiveStores get() = base.base.base.base.base.base.base

    fun matchesSource(pointer: ActiveGenerationPointer): Boolean =
        pointer.sequence == sourceSequence && pointer.generationId == fiveStores.fourStore.manifest.sourceGenerationId
}

/** Canonical FBS2v13 plaintext. Portable authentication uses the existing FAROBAK2 envelope. */
internal object FaroV5Household16Fbs2Codec {
    private const val MAGIC = 0x46425332
    private const val VERSION = 13
    private const val DIGEST_BYTES = 32
    private const val HEADER_BYTES = 4 * Int.SIZE_BYTES + 2 * DIGEST_BYTES
    private const val MAX_BYTES = FaroV5FiveStoreSemanticCodec.MAX_PLAINTEXT_BYTES
    private const val MAX_KITCHEN_BYTES = 4 * 1024 * 1024
    private const val MAX_ROWS = 8192
    private const val MIN_KITCHEN_BYTES = Long.SIZE_BYTES + 6 * Int.SIZE_BYTES

    fun encode(snapshot: FaroV5Household16Fbs2Snapshot): ByteArray {
        validate(snapshot)
        val base = FaroV5Household15Fbs2Codec.encode(snapshot.base)
        try {
            val kitchen = encodeKitchen(snapshot)
            try {
                val size = HEADER_BYTES.toLong() + base.size + kitchen.size
                require(size <= MAX_BYTES) { "FBS2v13 plaintext budget exceeded" }
                val bytes = ByteArrayOutputStream(size.toInt())
                DataOutputStream(bytes).use {
                    it.writeInt(MAGIC)
                    it.writeInt(VERSION)
                    it.writeInt(base.size)
                    it.writeInt(kitchen.size)
                    it.write(digest(base))
                    it.write(digest(kitchen))
                    it.write(base)
                    it.write(kitchen)
                }
                return bytes.toByteArray()
            } finally {
                kitchen.fill(0)
            }
        } finally {
            base.fill(0)
        }
    }

    fun decode(bytes: ByteArray): FaroV5Household16Fbs2Snapshot {
        require(bytes.size in (HEADER_BYTES + MIN_KITCHEN_BYTES + 1)..MAX_BYTES)
        try {
            return DataInputStream(ByteArrayInputStream(bytes)).use { input ->
                require(input.readInt() == MAGIC && input.readInt() == VERSION) { "FBS2v13 magic/version differs" }
                val baseSize = input.readInt()
                val kitchenSize = input.readInt()
                require(baseSize > 0 && kitchenSize in MIN_KITCHEN_BYTES..MAX_KITCHEN_BYTES &&
                    HEADER_BYTES.toLong() + baseSize + kitchenSize == bytes.size.toLong()) {
                    "FBS2v13 section lengths differ"
                }
                val baseDigest = ByteArray(DIGEST_BYTES).also(input::readFully)
                val kitchenDigest = ByteArray(DIGEST_BYTES).also(input::readFully)
                val base = ByteArray(baseSize)
                val kitchen = ByteArray(kitchenSize)
                try {
                    input.readFully(base)
                    input.readFully(kitchen)
                    require(MessageDigest.isEqual(baseDigest, digest(base)) &&
                        MessageDigest.isEqual(kitchenDigest, digest(kitchen))) { "FBS2v13 digest differs" }
                    val nested = FaroV5Household15Fbs2Codec.decode(base)
                    val snapshot = decodeKitchen(nested, kitchen)
                    val canonical = encode(snapshot)
                    try {
                        require(bytes.contentEquals(canonical)) { "FBS2v13 is noncanonical" }
                    } finally {
                        canonical.fill(0)
                    }
                    snapshot
                } finally {
                    base.fill(0)
                    kitchen.fill(0)
                }
            }
        } catch (failure: EOFException) {
            throw IllegalArgumentException("Truncated FBS2v13", failure)
        }
    }

    private fun encodeKitchen(snapshot: FaroV5Household16Fbs2Snapshot): ByteArray {
        val bytes = ByteArrayOutputStream()
        val rows = snapshot.kitchen
        DataOutputStream(bytes).use { out ->
            out.writeLong(snapshot.sourceSequence)
            out.writeSection(rows.recipes, bytes) {
                ref(it.eventRef)
                ref(it.recipeRef)
                ref(it.principal)
                writeLong(it.revision)
                ref(it.type.name)
                optional(it.title)
                writeInt(it.baseServings ?: 0)
                ref(it.transactionRef)
            }
            out.writeSection(rows.ingredients, bytes) {
                ref(it.recipeEventRef)
                ref(it.principal)
                writeInt(it.line)
                ref(it.stockItemRef)
                ref(it.unit.name)
                writeInt(it.thousandths)
                optional(it.sourceRef)
            }
            out.writeSection(rows.meals, bytes) {
                ref(it.eventRef)
                ref(it.mealRef)
                ref(it.principal)
                writeLong(it.revision)
                ref(it.type.name)
                ref(it.recipeEventRef)
                writeLong(it.day)
                writeInt(it.servings)
                ref(it.transactionRef)
            }
            out.writeSection(rows.preparations, bytes) {
                ref(it.eventRef)
                ref(it.principal)
                ref(it.type.name)
                ref(it.recipeEventRef)
                optional(it.mealEventRef)
                optional(it.originRef)
                writeInt(it.servings)
                ref(it.transactionRef)
            }
            out.writeSection(rows.consumptionLinks, bytes) {
                ref(it.stockEventRef)
                ref(it.preparationEventRef)
                ref(it.principal)
                ref(it.type.name)
            }
            out.writeSection(rows.preparedFood, bytes) {
                ref(it.eventRef)
                ref(it.preparationEventRef)
                ref(it.principal)
                ref(it.type.name)
                optional(it.originRef)
                ref(it.unit.name)
                writeInt(it.thousandths)
                writeLong(it.revision)
                ref(it.transactionRef)
            }
        }
        return bytes.toByteArray()
    }

    private fun decodeKitchen(base: FaroV5Household15Fbs2Snapshot, bytes: ByteArray): FaroV5Household16Fbs2Snapshot =
        DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            val sequence = input.readLong()
            val rows = Household16KitchenBackupRows(
                recipes = input.readSection {
                    KitchenRecipeRow(ref(), ref(), ref(), readLong(), enumValueOf(ref()), optional(640),
                        readInt().takeUnless { it == 0 }, ref())
                },
                ingredients = input.readSection {
                    KitchenIngredientRow(ref(), ref(), readInt(), ref(), enumValueOf(ref()), readInt(), optional())
                },
                meals = input.readSection {
                    KitchenMealRow(ref(), ref(), ref(), readLong(), enumValueOf(ref()), ref(), readLong(), readInt(), ref())
                },
                preparations = input.readSection {
                    KitchenPreparationRow(ref(), ref(), enumValueOf(ref()), ref(), optional(), optional(), readInt(), ref())
                },
                consumptionLinks = input.readSection {
                    KitchenConsumptionLink(ref(), ref(), ref(), enumValueOf(ref()))
                },
                preparedFood = input.readSection {
                    KitchenPreparedFoodRow(ref(), ref(), ref(), enumValueOf(ref()), optional(), enumValueOf(ref()),
                        readInt(), readLong(), ref())
                },
            )
            require(input.available() == 0) { "FBS2v13 trailing Kitchen bytes" }
            FaroV5Household16Fbs2Snapshot(base, sequence, rows)
        }

    private fun validate(snapshot: FaroV5Household16Fbs2Snapshot) {
        require(snapshot.sourceSequence > 0) { "FBS2v13 invalid source generation sequence" }
        val k = snapshot.kitchen
        require(listOf(k.recipes.size, k.ingredients.size, k.meals.size, k.preparations.size,
            k.consumptionLinks.size, k.preparedFood.size).all { it <= MAX_ROWS })
        val receipts = snapshot.fiveStores.fourStore.reality.committedReceipts
            .mapTo(HashSet()) { it.transactionId }
        val usedTransactions = HashSet<String>()
        fun requireTransaction(ref: String) {
            require(ref in receipts && usedTransactions.add(ref)) { "FBS2v13 missing or reused Kitchen receipt" }
        }

        val recipes = index(k.recipes, KitchenRecipeRow::eventRef)
        val meals = index(k.meals, KitchenMealRow::eventRef)
        val preparations = index(k.preparations, KitchenPreparationRow::eventRef)
        index(k.preparedFood, KitchenPreparedFoodRow::eventRef)
        index(k.consumptionLinks, KitchenConsumptionLink::stockEventRef)

        val ingredientsByRecipe = k.ingredients.groupBy(KitchenIngredientRow::recipeEventRef)
        require(k.ingredients == k.ingredients.sortedWith(compareBy({ it.recipeEventRef }, { it.line })))
        for ((recipeRef, ingredients) in ingredientsByRecipe) {
            val recipe = requireNotNull(recipes[recipeRef])
            require(recipe.type == KitchenRecipeChange.SAVE)
            for ((line, ingredient) in ingredients.withIndex()) {
                require(ingredient.line == line && ingredient.principal == recipe.principal &&
                    ingredient.thousandths > 0)
                requireRef(ingredient.stockItemRef)
                ingredient.sourceRef?.let(::requireRef)
            }
        }
        val recipeRevisions = k.recipes.associateBy { Triple(it.principal, it.recipeRef, it.revision) }
        require(recipeRevisions.size == k.recipes.size)
        for (recipe in k.recipes) {
            listOf(recipe.principal, recipe.recipeRef, recipe.transactionRef).forEach(::requireRef)
            require(recipe.revision > 0)
            requireTransaction(recipe.transactionRef)
            when (recipe.type) {
                KitchenRecipeChange.SAVE -> {
                    val title = requireNotNull(recipe.title)
                    require(title.length in 1..160 && title.isNotBlank() && title == title.trim() &&
                        title.none(Char::isISOControl) && Charsets.UTF_8.newEncoder().canEncode(title))
                    require((recipe.baseServings ?: 0) > 0 && recipe.eventRef in ingredientsByRecipe)
                }
                KitchenRecipeChange.DELETE -> {
                    require(recipe.title == null && recipe.baseServings == null)
                    val previous = recipeRevisions[Triple(recipe.principal, recipe.recipeRef, recipe.revision - 1)]
                    require(previous?.type == KitchenRecipeChange.SAVE)
                }
            }
        }

        fun requireSavedRecipe(ref: String, principal: String) {
            val recipe = requireNotNull(recipes[ref])
            require(recipe.type == KitchenRecipeChange.SAVE && recipe.principal == principal)
        }
        val mealRevisions = k.meals.associateBy { Triple(it.principal, it.mealRef, it.revision) }
        require(mealRevisions.size == k.meals.size)
        for (meal in k.meals) {
            listOf(meal.principal, meal.mealRef, meal.transactionRef).forEach(::requireRef)
            require(meal.revision > 0 && meal.day in -719162L..2932896L && meal.servings > 0)
            requireSavedRecipe(meal.recipeEventRef, meal.principal)
            requireTransaction(meal.transactionRef)
            if (meal.type == KitchenMealChange.CANCEL) {
                val prior = requireNotNull(mealRevisions[Triple(meal.principal, meal.mealRef, meal.revision - 1)])
                require(prior.type == KitchenMealChange.PLAN && prior.recipeEventRef == meal.recipeEventRef &&
                    prior.day == meal.day && prior.servings == meal.servings)
            }
        }
        val reversedPreparations = HashSet<String>()
        for (prep in k.preparations) {
            listOf(prep.principal, prep.transactionRef).forEach(::requireRef)
            requireSavedRecipe(prep.recipeEventRef, prep.principal)
            require(prep.servings > 0)
            requireTransaction(prep.transactionRef)
            prep.mealEventRef?.let { ref ->
                val meal = requireNotNull(meals[ref])
                require(meal.type == KitchenMealChange.PLAN && meal.principal == prep.principal &&
                    meal.recipeEventRef == prep.recipeEventRef)
            }
            if (prep.type == KitchenPreparationChange.PREPARED) {
                require(prep.originRef == null)
            } else {
                val origin = requireNotNull(preparations[requireNotNull(prep.originRef)])
                require(origin.type == KitchenPreparationChange.PREPARED && origin.principal == prep.principal &&
                    origin.recipeEventRef == prep.recipeEventRef && origin.servings == prep.servings &&
                    reversedPreparations.add(origin.eventRef))
            }
        }

        validateStock(snapshot, preparations, recipes, ingredientsByRecipe)
        validatePreparedFood(k.preparedFood, preparations, ::requireTransaction)
    }

    private fun validateStock(
        snapshot: FaroV5Household16Fbs2Snapshot,
        preps: Map<String, KitchenPreparationRow>,
        recipes: Map<String, KitchenRecipeRow>,
        ingredients: Map<String, List<KitchenIngredientRow>>,
    ) {
        val stockEvents = snapshot.base.consumptions.associateBy { it.eventId }
        val historic = snapshot.base.base.base
        val purchases = historic.purchases.associateBy { it.purchaseRef }
        val receipts = historic.base.receipts.receipts.groupBy { it.purchaseRef }
        val compensation = historic.compensations.groupBy { it.purchaseRef }
        val stockByPurchase = snapshot.base.consumptions.groupBy { it.sourceRef }
        val linked = snapshot.kitchen.consumptionLinks.groupBy { it.preparationEventRef }
        for (link in snapshot.kitchen.consumptionLinks) {
            val prep = requireNotNull(preps[link.preparationEventRef])
            val event = requireNotNull(stockEvents[link.stockEventRef])
            val source = requireNotNull(purchases[event.sourceRef])
            require(prep.principal == link.principal && event.principal == link.principal && prep.type == link.type &&
                source.confirmedBy == event.principal && source.stockItemRef == event.stockItemRef &&
                source.unit == event.unit && source.provenance == "MANUAL_EXPLICIT" && event.reservationRef == null)
            val expected = if (prep.type == KitchenPreparationChange.PREPARED) {
                Household15ConsumptionEventType.CONSUME
            } else {
                Household15ConsumptionEventType.CONSUME_UNDO
            }
            require(event.type == expected)
            val received = receipts[source.purchaseRef].orEmpty()
                .filter { it.revision < event.revision }
                .sumOf { it.quantityThousandths.toLong() }
            require(received > 0L) { "FBS2v13 Kitchen consumption has no received lot" }
            if (event.type == Household15ConsumptionEventType.CONSUME) {
                val reversedReceiptUnits = compensation[source.purchaseRef].orEmpty()
                    .filter { it.revision < event.revision }
                    .sumOf { it.quantityThousandths.toLong() }
                val earlierConsumption = stockByPurchase[source.purchaseRef].orEmpty()
                    .filter { it.revision < event.revision }
                    .sumOf {
                        it.quantityThousandths.toLong() *
                            if (it.type == Household15ConsumptionEventType.CONSUME) 1L else -1L
                    }
                require(event.quantityThousandths <= received - reversedReceiptUnits - earlierConsumption) {
                    "FBS2v13 Kitchen consumption exceeds its own received lot"
                }
            }
        }
        for (prep in preps.values) {
            val lines = requireNotNull(linked[prep.eventRef]).map { stockEvents.getValue(it.stockEventRef) }
            if (prep.type == KitchenPreparationChange.UNDO) {
                val original = requireNotNull(linked[requireNotNull(prep.originRef)]).map { stockEvents.getValue(it.stockEventRef) }
                val quantities = lines.groupBy { it.consumptionRef }
                    .mapValues { (_, rows) -> rows.sumOf { it.quantityThousandths.toLong() } }
                require(quantities == original.associate { it.eventId to it.quantityThousandths.toLong() })
            } else {
                validatePreparedAmounts(recipes.getValue(prep.recipeEventRef), ingredients.getValue(prep.recipeEventRef), prep, lines)
            }
        }
    }

    private fun validatePreparedAmounts(
        recipe: KitchenRecipeRow,
        ingredients: List<KitchenIngredientRow>,
        prep: KitchenPreparationRow,
        lines: List<Household15ConsumptionBackupRow>,
    ) {
        val definition = HouseholdRecipe(
            HouseholdRecipeId(recipe.recipeRef), requireNotNull(recipe.title), requireNotNull(recipe.baseServings),
            ingredients.map {
                HouseholdRecipeIngredient(
                    HouseholdRecipeStockItemRef(it.stockItemRef), HouseholdNeedQuantity(it.thousandths.toLong(), it.unit),
                    it.sourceRef?.let(::HouseholdRecipeSourceRef),
                )
            },
            recipe.revision,
        )
        val rounded = definition.preview(prep.servings).ingredients.associate {
            Triple(it.stockItemRef.value, it.quantity.unit.name, it.sourceRef?.value) to it.quantity.thousandths
        }
        val expected = rounded.entries.groupBy { it.key.first to it.key.second }
            .mapValues { (_, rows) -> rows.sumOf { it.value } }
        val actual = lines.groupBy { it.stockItemRef to it.unit }
            .mapValues { (_, rows) -> rows.sumOf { it.quantityThousandths.toLong() } }
        require(expected == actual) { "FBS2v13 preparation has partial or extra ingredient consumption" }
        val lots = lines.groupBy { Triple(it.stockItemRef, it.unit, it.sourceRef) }
            .mapValues { (_, rows) -> rows.sumOf { it.quantityThousandths.toLong() } }
        require(rounded.all { (key, amount) -> key.third == null || (lots[key] ?: 0L) >= amount })
    }

    private fun validatePreparedFood(
        rows: List<KitchenPreparedFoodRow>,
        preparations: Map<String, KitchenPreparationRow>,
        checkReceipt: (String) -> Unit,
    ) {
        for ((prepRef, events) in rows.groupBy { it.preparationEventRef }) {
            val prep = requireNotNull(preparations[prepRef])
            require(prep.type == KitchenPreparationChange.PREPARED)
            var previousRevision = 0L
            val seen = HashMap<String, KitchenPreparedFoodRow>()
            val balance = HashMap<String, Long>()
            val reversible = HashMap<String, Long>()
            for (row in events.sortedBy { it.revision }) {
                require(row.principal == prep.principal && row.thousandths > 0 && row.revision > previousRevision)
                requireRef(row.transactionRef)
                checkReceipt(row.transactionRef)
                previousRevision = row.revision
                val amount = row.thousandths.toLong()
                if (row.type == KitchenFoodChange.CONFIRM_LEFTOVER) {
                    require(row.originRef == null)
                    balance[row.eventRef] = amount
                    reversible[row.eventRef] = amount
                } else {
                    val origin = requireNotNull(seen[requireNotNull(row.originRef)])
                    require(origin.unit == row.unit)
                    when (row.type) {
                        KitchenFoodChange.USE -> {
                            require(origin.type == KitchenFoodChange.CONFIRM_LEFTOVER)
                            val total = balance.getValue(origin.eventRef)
                            require(amount <= total)
                            balance[origin.eventRef] = total - amount
                            reversible[row.eventRef] = amount
                        }
                        KitchenFoodChange.UNDO -> {
                            val remaining = reversible[origin.eventRef] ?: 0L
                            require(amount <= remaining)
                            reversible[origin.eventRef] = remaining - amount
                            if (origin.type == KitchenFoodChange.CONFIRM_LEFTOVER) {
                                val total = balance.getValue(origin.eventRef)
                                require(amount <= total)
                                balance[origin.eventRef] = total - amount
                            } else {
                                val lot = requireNotNull(origin.originRef)
                                balance[lot] = balance.getValue(lot) + amount
                            }
                        }
                        KitchenFoodChange.CONFIRM_LEFTOVER -> error("Unexpected prepared-food event")
                    }
                }
                seen[row.eventRef] = row
            }
        }
    }

    private fun <T> index(rows: List<T>, key: (T) -> String): Map<String, T> {
        val refs = rows.map(key)
        refs.forEach(::requireRef)
        require(refs == refs.sorted() && refs.toSet().size == refs.size) { "FBS2v13 noncanonical or duplicate row keys" }
        return rows.associateBy(key)
    }

    private fun requireRef(value: String) {
        require(value.codePointCount(0, value.length) in 1..128 &&
            value.toByteArray(Charsets.UTF_8).size <= 384 && value.none { it <= ' ' || it == '\u007f' } &&
            Charsets.UTF_8.newEncoder().canEncode(value)) { "FBS2v13 invalid reference" }
    }

    private fun <T> DataOutputStream.writeSection(
        rows: List<T>, bytes: ByteArrayOutputStream, writeRow: DataOutputStream.(T) -> Unit,
    ) {
        writeInt(rows.size)
        for (row in rows) {
            writeRow(row)
            require(bytes.size() <= MAX_KITCHEN_BYTES) { "FBS2v13 Kitchen section budget exceeded" }
        }
    }

    private fun <T> DataInputStream.readSection(readRow: DataInputStream.() -> T): List<T> {
        val count = readInt()
        require(count in 0..MAX_ROWS && count <= available()) { "FBS2v13 invalid row count" }
        return List(count) { readRow() }
    }

    private fun DataOutputStream.ref(value: String) {
        val encoded = value.toByteArray(Charsets.UTF_8)
        writeShort(encoded.size)
        write(encoded)
    }

    private fun DataOutputStream.optional(value: String?) {
        writeByte(if (value == null) 0 else 1)
        if (value != null) ref(value)
    }

    private fun DataInputStream.optional(limit: Int = 384): String? = when (readUnsignedByte()) {
        0 -> null
        1 -> ref(limit)
        else -> throw IllegalArgumentException("FBS2v13 invalid optional-value marker")
    }

    private fun DataInputStream.ref(limit: Int = 384): String {
        val size = readUnsignedShort()
        require(size in 1..limit && size <= available()) { "FBS2v13 invalid field length" }
        val bytes = ByteArray(size).also(::readFully)
        val value = bytes.toString(Charsets.UTF_8)
        require(value.toByteArray(Charsets.UTF_8).contentEquals(bytes)) { "FBS2v13 invalid UTF-8" }
        return value
    }

    private fun digest(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)
}
