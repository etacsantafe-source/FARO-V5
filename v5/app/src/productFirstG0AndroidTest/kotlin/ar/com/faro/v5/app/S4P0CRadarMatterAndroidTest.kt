package ar.com.faro.v5.app

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4P0CRadarMatterAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val menu = hasContentDescription("Abrir menú") and hasClickAction() and isEnabled()
    private val homeQuery = "Consultar Asuntos en Inicio"
    private val detailQuery = "Consultar Radar de este asunto"
    private val first = "Asunto vencido: Asunto demo 1"
    private val detail = "Asunto seleccionado: Asunto demo 1"

    @Test fun homeRanksFourUniqueMattersAndOpensAnExactSeparatelyAuthorizedDetail() {
        lateinit var root: Path
        lateinit var objective: Path
        rule.activityRule.scenario.onActivity {
            assertEquals("ar.com.faro.alpha.productfirstdev", it.packageName)
            assertEquals(35, android.os.Build.VERSION.SDK_INT)
            assertEquals(2f, it.resources.configuration.fontScale, 0.001f)
            assertEquals(PackageManager.PERMISSION_DENIED, it.checkSelfPermission("android.permission.INTERNET"))
            val base = it.noBackupFilesDir.toPath()
            root = base.resolve(FaroV5ProductMatterSyntheticEnrollment.ROOT)
            objective = base.resolve(FaroV5ProductObjectiveSyntheticEnrollment.ROOT)
        }
        // The existing Objective regression may run in the same install; compare, don't erase.
        val objectiveBefore = dbHashes(objective)
        navigate("Inicio")
        expect(hasText(homeQuery) and hasClickAction())
        rule.onNodeWithText(first).assertDoesNotExist()
        touch(hasText(homeQuery) and hasClickAction())
        expect(hasText(first))
        val visible = rule.onAllNodesWithText("Asunto vencido: Asunto demo ", substring = true)
            .fetchSemanticsNodes().map { it.config[androidx.compose.ui.semantics.SemanticsProperties.Text].single().text }
        assertEquals((1..4).map { "Asunto vencido: Asunto demo $it" }, visible)
        rule.onNodeWithText("Cobertura parcial · 1 de 6 fuentes vigentes").assertExists()
        rule.onNodeWithText("Objetivo vencido: Practicar dibujo técnico").assertDoesNotExist()
        val before = dbHashes(root)
        assertTrue(before.size >= 5)
        assertEquals(objectiveBefore, dbHashes(objective))
        touch(hasText("Abrir Asunto demo 1") and hasClickAction())
        expect(hasText(detailQuery))
        rule.onNodeWithText(detail).assertDoesNotExist()
        touch(hasText(detailQuery) and hasClickAction())
        expect(hasText(detail))
        rule.onNodeWithText("matter:p0c-matter-1:snapshot:", substring = true).assertExists()
        rule.onNodeWithText("Asunto seleccionado: Asunto demo 2").assertDoesNotExist()
        assertEquals(before, dbHashes(root))

        navigate("Inicio")
        rule.onNodeWithText(first).assertDoesNotExist()
        navigate("Asuntos")
        rule.onNodeWithText(detailQuery).assertDoesNotExist()
        rule.onNodeWithText(detail).assertDoesNotExist()
        navigate("Inicio")
        touch(menu, scroll = false)
        val create = hasContentDescription("Crear una conversación nueva") and hasClickAction()
        touch(create, scroll = false)
        expect(hasText("Sin fuentes habilitadas"))
        rule.onNodeWithText(homeQuery).assertDoesNotExist()
        rule.onNodeWithText(detail).assertDoesNotExist()
        assertEquals(before, dbHashes(root))
    }

    @Test fun wrongSelectorAndRevokedInstallationCannotExposeMatters() {
        lateinit var app: Context
        lateinit var witness: Path
        rule.activityRule.scenario.onActivity {
            app = it.applicationContext
            witness = it.noBackupFilesDir.toPath().resolve(FaroV5ProductMatterSyntheticEnrollment.RECORD)
        }
        assertNull(FaroV5ProductMatterSyntheticEnrollment.read(app, listOf("p0c-matter-forbidden")) { true })
        navigate("Inicio")
        touch(hasText(homeQuery) and hasClickAction())
        expect(hasText(first))
        val authentic = Files.readAllBytes(witness)
        try {
            Files.write(witness, "invalid test witness".toByteArray())
            rule.waitUntil(15_000) { rule.onAllNodesWithText(first).fetchSemanticsNodes().isEmpty() }
            touch(hasText(homeQuery) and hasClickAction())
            expect(hasText("Cobertura no disponible", substring = true) or hasText("Radar no disponible"))
            rule.onNodeWithText("Abrir Asunto demo 1").assertDoesNotExist()
        } finally {
            Files.write(witness, authentic)
        }
    }

    private fun expect(m: SemanticsMatcher) =
        rule.waitUntil(55_000) { runCatching { rule.onAllNodes(m).fetchSemanticsNodes().size == 1 }.getOrDefault(false) }
    private fun touch(m: SemanticsMatcher, scroll: Boolean = true) {
        expect(m)
        rule.activityRule.scenario.onActivity { assertTrue("ProductFirst requiere foco real", it.hasWindowFocus()) }
        val node = rule.onNode(m)
        if (scroll) node.performScrollTo()
        node.performTouchInput { click() }
    }
    private fun navigate(name: String) {
        touch(menu, scroll = false)
        touch(hasText(name) and hasClickAction())
    }

    private fun dbHashes(root: Path): Map<String, List<Byte>> {
        if (!Files.isDirectory(root)) return emptyMap()
        return Files.walk(root).use { tree ->
            tree.filter { it.fileName.toString().endsWith(".db") }.toList().associate {
                root.relativize(it).toString() to MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(it)).toList()
            }
        }
    }
}
