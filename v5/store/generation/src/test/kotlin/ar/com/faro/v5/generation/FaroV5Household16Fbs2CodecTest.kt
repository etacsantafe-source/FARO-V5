package ar.com.faro.v5.generation

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.BackupSetId
import ar.com.faro.v5.maintenance.FileActiveGenerationPointer
import ar.com.faro.v5.maintenance.GenerationStoreFiles
import ar.com.faro.v5.maintenance.MaintenanceOperationId
import ar.com.faro.v5.maintenance.MaterialWriteGateQuiescence
import ar.com.faro.v5.maintenance.StorageGenerationDescriptor
import ar.com.faro.v5.maintenance.StorageGenerationId
import ar.com.faro.v5.owner.household.api.HouseholdNeedUnit.UNIT
import ar.com.faro.v5.store.reality.Household16KitchenBackupRows
import ar.com.faro.v5.store.reality.KitchenConsumptionLink
import ar.com.faro.v5.store.reality.KitchenFoodChange
import ar.com.faro.v5.store.reality.KitchenIngredientRow
import ar.com.faro.v5.store.reality.KitchenMealChange
import ar.com.faro.v5.store.reality.KitchenMealRow
import ar.com.faro.v5.store.reality.KitchenPreparationChange
import ar.com.faro.v5.store.reality.KitchenPreparationRow
import ar.com.faro.v5.store.reality.KitchenPreparedFoodRow
import ar.com.faro.v5.store.reality.KitchenRecipeChange
import ar.com.faro.v5.store.reality.KitchenRecipeRow
import java.nio.ByteBuffer
import java.nio.file.Path
import java.security.MessageDigest
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class FaroV5Household16Fbs2CodecTest {
    @TempDir lateinit var root: Path
    private val codec = FaroV5Household16Fbs2Codec
    private val crypto = FaroV5FiveStorePortableBackupCrypto()
    private val secret = "FBS2v13 test only".toCharArray()

    @Test
    fun roundTripsAllKitchenSectionsAndKeepsV12Bytes() {
        val value = fixture()
        val bytes = codec.encode(value)
        val historicalSize = ByteBuffer.wrap(bytes).getInt(8)
        assertEquals(13, ByteBuffer.wrap(bytes).getInt(4))
        assertArrayEquals(FaroV5Household15Fbs2Codec.encode(value.base), bytes.copyOfRange(80, 80 + historicalSize))
        assertEquals(value, codec.decode(bytes))
        assertArrayEquals(bytes, codec.encode(codec.decode(bytes)))
    }

    @Test
    fun authenticatesCompleteV13InTheExistingEnvelope() {
        val value = fixture()
        val archive = crypto.sealWithHouseholdKitchen16(value, secret)
        val opened = crypto.openWithHouseholdKitchen16(archive, secret)
        assertEquals(FiveStoreAuthenticatedPayload.Opened(value), opened)
    }

    @Test
    fun rejectsWrongPassphraseAndChangedCiphertext() {
        val archive = crypto.sealWithHouseholdKitchen16(fixture(), secret)
        requireRejected(archive, "a different secret".toCharArray())
        archive[archive.lastIndex] = (archive.last().toInt() xor 1).toByte()
        requireRejected(archive)
    }

    @Test
    fun rejectsV12WhenOpenedAsV13() {
        val v12 = fixture().base
        rejects { codec.decode(FaroV5Household15Fbs2Codec.encode(v12)) }
        requireRejected(crypto.sealWithHouseholdConsumption15(v12, secret))
    }

    @Test
    fun rejectsTamperedHeaderExtraAndTruncatedBytes() {
        val bytes = codec.encode(fixture())
        rejects { codec.decode(bytes + 0.toByte()) }
        rejects { codec.decode(bytes.copyOf(bytes.size - 1)) }
        val header = bytes.copyOf()
        ByteBuffer.wrap(header).putInt(8, Int.MAX_VALUE)
        rejects { codec.decode(header) }
        val tamper = bytes.copyOf()
        tamper[tamper.lastIndex] = (tamper.last().toInt() xor 1).toByte()
        rejects { codec.decode(tamper) }
    }

    @Test
    fun rejectsMalformedUtf8EvenWithAMatchingDigest() {
        val bytes = codec.encode(fixture())
        val kitchenStart = 80 + ByteBuffer.wrap(bytes).getInt(8)
        bytes[kitchenStart + 14] = 0x80.toByte()
        refreshDigest(bytes, kitchenStart)
        rejects { codec.decode(bytes) }
    }

    @Test
    fun requiresAllTypedSectionsIncludingEmptyOnes() {
        val snapshot = fixture().copy(kitchen = Household16KitchenBackupRows())
        val bytes = codec.encode(snapshot)
        assertEquals(snapshot, codec.decode(bytes))
        val missingSection = bytes.copyOf(bytes.size - 4)
        val header = ByteBuffer.wrap(missingSection)
        header.putInt(12, header.getInt(12) - 4)
        refreshDigest(missingSection, 80 + header.getInt(8))
        rejects { codec.decode(missingSection) }
    }

    @Test
    fun rejectsDuplicateAndUnorderedRelationalKeys() {
        val v = fixture()
        rejects { codec.encode(v.copy(kitchen = v.kitchen.copy(recipes = v.kitchen.recipes + v.kitchen.recipes))) }
        val changes = v.kitchen.preparedFood
        assertTrue(changes.size > 1)
        rejects { codec.encode(v.copy(kitchen = v.kitchen.copy(preparedFood = changes.reversed()))) }
    }

    @Test
    fun boundsRowCountAndQuantitiesAndRejectsInvalidUnicode() {
        val v = fixture()
        val ingredient = v.kitchen.ingredients.single()
        rejects { codec.encode(v.copy(kitchen = v.kitchen.copy(ingredients = List(8193) { ingredient }))) }
        rejects { codec.encode(v.copy(kitchen = v.kitchen.copy(ingredients = listOf(ingredient.copy(thousandths = Int.MIN_VALUE))))) }
        rejects { codec.encode(v.copy(kitchen = v.kitchen.copy(ingredients = listOf(ingredient.copy(stockItemRef = "\ud800"))))) }
    }

    @Test
    fun rejectsForeignPrincipalAndMissingCommittedReceipt() {
        val v = fixture()
        val recipe = v.kitchen.recipes.single()
        val ingredient = v.kitchen.ingredients.single()
        rejects { codec.encode(v.copy(kitchen = v.kitchen.copy(recipes = listOf(recipe.copy(transactionRef = "missing"))))) }
        rejects { codec.encode(v.copy(kitchen = v.kitchen.copy(ingredients = listOf(ingredient.copy(principal = "different"))))) }
    }

    @Test
    fun rejectsPartialConsumptionAndUnverifiedOrigins() {
        val v = fixture()
        val link = v.kitchen.consumptionLinks.single()
        rejects { codec.encode(v.copy(kitchen = v.kitchen.copy(consumptionLinks = emptyList()))) }
        rejects { codec.encode(v.copy(kitchen = v.kitchen.copy(consumptionLinks = listOf(link.copy(stockEventRef = "missing"))))) }
        val badQuantity = v.kitchen.ingredients.single().copy(thousandths = 1001)
        rejects { codec.encode(v.copy(kitchen = v.kitchen.copy(ingredients = listOf(badQuantity)))) }
    }

    @Test
    fun rejectsWrongPurchaseSourceAndReservedStock() {
        val v = fixture()
        val consumed = v.base.consumptions.single()
        for (invalid in listOf(consumed.copy(sourceRef = "missing"), consumed.copy(reservationRef = "reserve"))) {
            rejects { codec.encode(v.copy(base = v.base.copy(consumptions = listOf(invalid)))) }
        }
    }

    @Test
    fun preventsUsingMoreThanTheConfirmedLeftovers() {
        val v = fixture()
        val rows = v.kitchen.preparedFood.map {
            if (it.type == KitchenFoodChange.USE) it.copy(thousandths = 1501) else it
        }
        rejects { codec.encode(v.copy(kitchen = v.kitchen.copy(preparedFood = rows))) }
    }

    @Test
    fun sourceBindingRejectsOldSequenceAndOtherGeneration() {
        val v = fixture()
        val original = v.fiveStores.fourStore.manifest.sourceGenerationId
        val pointer = ActiveGenerationPointer(v.sourceSequence, original)
        assertTrue(v.matchesSource(pointer))
        assertFalse(v.matchesSource(pointer.copy(sequence = pointer.sequence + 1)))
        assertFalse(v.matchesSource(pointer.copy(generationId = StorageGenerationId("different"))))
        rejects { codec.encode(v.copy(sourceSequence = 0)) }
    }

    private fun fixture(): FaroV5Household16Fbs2Snapshot {
        val lease = MaterialWriteGateQuiescence(SingleProcessMaterialWriteGate())
        val pointer = FileActiveGenerationPointer(root)
        val origin = checkNotNull(pointer.compareAndSet(null, StorageGenerationId("kitchen-origin")))
        val stage = FaroV5WorkspaceV2StageOwner(root).stageFreshPlanning8AndVerify(
            StorageGenerationDescriptor(StorageGenerationId("kitchen-stage"), "fbs2-v13-test", 1),
        )
        FaroV5Finance9StagedMigration(root, lease).migrate(
            MaintenanceOperationId("kitchen-finance"), stage, origin, "a".repeat(64), 2L,
        )
        FaroV5GenerationStoreGraph.openQuarantinedAuxiliaryReceiptV4Stage(stage, pointer).close()
        // Standalone schema/format receipts. No runtime Review/Apply is certified by this fixture.
        BundledSQLiteDriver().open(stage.directory.resolve(GenerationStoreFiles.REALITY).toString()).use { db ->
            for ((index, event) in listOf("recipe", "meal", "prep", "confirm", "use").withIndex()) {
                val fingerprint = "%064x".format(index + 1)
                db.execSQL("INSERT INTO apply_attempt VALUES ('tx-$event','$fingerprint','COMMITTED')")
                db.execSQL("INSERT INTO execution_receipt VALUES ('receipt-$event','tx-$event','$fingerprint',2)")
            }
            db.execSQL("PRAGMA wal_checkpoint(TRUNCATE)")
        }
        val archive = FaroV5Auxiliary4ArchiveCoordinator(root, lease).captureAuthenticated(
            MaintenanceOperationId("kitchen-backup"), BackupSetId("kitchen-backup"), stage, origin, "5.0-dev", 3L, secret,
        )
        val auxiliary = when (val opened = crypto.openWithReceipts(archive, secret)) {
            is FiveStoreAuthenticatedPayload.Opened -> opened.payload
            is FiveStoreAuthenticatedPayload.Rejected -> error("Fixture rejected: " + opened.reason)
        }
        val v6 = FaroV5Household10Fbs2Snapshot(auxiliary, Household10BackupSection(0, emptyList()))
        val receipt = Household11ReceiptBackupRow("r01", "i01", "purchase", "yerba", 7000, "UNIT", 0, 20, 1)
        val purchase = Household12PurchaseBackupRow(
            "purchase", "yerba", 10000, "UNIT", "human", 1, "MANUAL_EXPLICIT", 1,
        )
        val v10 = FaroV5Household13Fbs2Snapshot(
            FaroV5Household11Fbs2Snapshot(v6, Household11ReceiptBackupSection(1, listOf(receipt))),
            listOf(purchase), emptyList(),
        )
        val consumption = Household15ConsumptionBackupRow(
            "consume", "intent", Household15ConsumptionEventType.CONSUME, "consume",
            "yerba", "UNIT", 1000, "human", "purchase", null, 30, 30, 2,
        )
        val base = FaroV5Household15Fbs2Snapshot(FaroV5Household14Fbs2Snapshot(v10, emptyList()), listOf(consumption))
        val rows = Household16KitchenBackupRows(
            recipes = listOf(KitchenRecipeRow("r1", "recipe", "human", 1, KitchenRecipeChange.SAVE, "Mate", 2, "tx-recipe")),
            ingredients = listOf(KitchenIngredientRow("r1", "human", 0, "yerba", UNIT, 1000, "purchase")),
            meals = listOf(KitchenMealRow("m1", "meal", "human", 1, KitchenMealChange.PLAN, "r1", 20600, 2, "tx-meal")),
            preparations = listOf(KitchenPreparationRow(
                "p1", "human", KitchenPreparationChange.PREPARED, "r1", "m1", null, 2, "tx-prep",
            )),
            consumptionLinks = listOf(KitchenConsumptionLink("consume", "p1", "human", KitchenPreparationChange.PREPARED)),
            preparedFood = listOf(
                KitchenPreparedFoodRow("leftover", "p1", "human", KitchenFoodChange.CONFIRM_LEFTOVER, null, UNIT, 1500, 1, "tx-confirm"),
                KitchenPreparedFoodRow("usage", "p1", "human", KitchenFoodChange.USE, "leftover", UNIT, 1000, 2, "tx-use"),
            ),
        )
        return FaroV5Household16Fbs2Snapshot(base, origin.sequence, rows)
    }

    private fun refreshDigest(bytes: ByteArray, kitchenStart: Int) {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes.copyOfRange(kitchenStart, bytes.size))
        digest.copyInto(bytes, 48)
    }

    private fun rejects(block: () -> Unit) {
        assertThrows(IllegalArgumentException::class.java) { block() }
    }

    private fun requireRejected(archive: ByteArray, passphrase: CharArray = secret) {
        assertInstanceOf(FiveStoreAuthenticatedPayload.Rejected::class.java,
            crypto.openWithHouseholdKitchen16(archive, passphrase))
    }
}
