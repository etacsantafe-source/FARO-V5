package ar.com.faro.v5.app

import ar.com.faro.v5.control.AiControlSnapshot
import ar.com.faro.v5.control.spi.SecretReader
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.runtime.*
import ar.com.faro.v5.platform.web.ApprovedChatEndpoint
import ar.com.faro.v5.platform.web.OpenAiCompatibleModelBinding
import java.util.concurrent.TimeUnit
import java.util.function.Predicate
import java.util.function.Supplier

/** Trusted F1 catalog, not a chat-supplied provider URL or credential. */
data class FaroV5TrustedAssistantComponents(
    val gateway: ModelGateway,
    val profile: Supplier<ModelProfileId>,
    val egressAdmission: Predicate<ConversationMessage>,
)

/**
 * Builds the REAL ComposedModelGateway only from an already-consented local
 * AiControlSnapshot and a Keystore-backed least-authority SecretReader.
 *
 * This is NOT a V2 cutover. All decisions are re-read before reasoning and
 * again for each Workspace fragment; revoked consent fails closed. The
 * provider capability entry is a static trusted catalog, NOT live discovery.
 */
class FaroV5TrustedModelGatewayFactory @JvmOverloads constructor(
    private val readControl: () -> AiControlSnapshot,
    private val secretReader: SecretReader,
    private val alphaFreeConfirmation: ((AiControlSnapshot) -> Long?)? = null,
) {
    fun create(): FaroV5TrustedAssistantComponents? {
        val initial = currentControl() ?: return null
        if (!initial.remoteReasoningEnabled || initial.activeProfile != DEFAULT_PROFILE)
            return null
        val credentialId = initial.credentialRefFor(BINDING_ID) ?: return null
        val freeAt = alphaFreeConfirmation?.invoke(initial)
        if (alphaFreeConfirmation != null && freeAt == null) return null

        val profile = ModelProfile(
            ref = DEFAULT_PROFILE,
            orderedBindings = listOf(ModelProfileBinding(BINDING_ID, DataEgressTarget.REMOTE_MODEL)),
        )
        val promptRef = if (alphaFreeConfirmation == null) PromptRef(PromptId("faro-v5-chat"), PromptVersion(2))
            else PromptRef(PromptId("faro-alpha-chat"), PromptVersion(1))
        val prompt = PromptArtifact(
            promptRef,
            CanonicalPayload.fromEncoded(
                "text/plain",
                (if (alphaFreeConfirmation != null) ALPHA_PROMPT else ("Sos FARO, un asistente personal. Respondé de forma clara y breve en español. " +
                    "No afirmes haber aplicado cambios sin un recibo de ejecución verificable. " +
                    "Solo si el usuario solicita cambiar su nombre declarado, respondé exclusivamente " +
                    "con JSON {\"type\":\"profile.update_declared\",\"display_name\":\"NOMBRE\"}. " +
                    "No incluyas otros campos ni afirmes que el cambio fue ejecutado. " +
                    "En otras consultas respondé normalmente."))
                    .toByteArray(Charsets.UTF_8),
            ),
        )
        val cache = FreshProviderCapabilityCache(
            MonotonicClock { System.nanoTime() },
            TimeUnit.HOURS.toNanos(6),
        )
        cache.replace(listOf(ProviderCapabilitySnapshot(
            BINDING_ID, ModelLifecycle.ACTIVE, setOf(ModelCapability.TEXT), 131072,
        )))
        val liveAuthorized = {
            val latest = currentControl()
            latest != null && latest.remoteReasoningEnabled &&
                latest.activeProfile == DEFAULT_PROFILE &&
                latest.credentialRefFor(BINDING_ID) == credentialId &&
                (alphaFreeConfirmation == null || (latest.revision == initial.revision &&
                    alphaFreeConfirmation.invoke(latest) == freeAt))
        }
        // Revocation is checked again immediately before credential access,
        // not only while resolving the gateway policy.
        val guardedSecrets = SecretReader { requested ->
            if (requested != credentialId || !liveAuthorized()) null
            else try { secretReader.readValueOrNull(requested) }
            catch (_: Exception) { null }
        }
        val policy = ModelGatewayPolicyResolver { request ->
            if (!liveAuthorized()) null
            else ModelGatewayPolicySnapshot(
                profileRef = DEFAULT_PROFILE,
                promptRef = promptRef,
                contextualFragments = emptyList(),
                contextBudget = ContextBudget(8192, 65536, 2),
                promptEstimatedTokens = if(alphaFreeConfirmation!=null) ALPHA_PROMPT.length else 64,
                requestEstimatedTokens = maxOf(1, (request.input.size + 3) / 4),
                promptSensitivity = EgressSensitivity.PUBLIC,
                requestSensitivity = EgressSensitivity.PRIVATE,
                maxOutputTokens = 2048L,
                pricing = if (freeAt == null) emptyList() else listOf(TrustedBindingPricing(
                    BINDING_ID, "USD", 0, 0, "Groq Free tier · explicit local session attestation", freeAt)),
                monetaryBudget = if (alphaFreeConfirmation != null) AiMonetaryBudget.Capped("USD", 0)
                    else currentControl()?.budget ?: AiMonetaryBudget.Capped("USD", 0),
                retryTimingConfig = AiRetryTimingConfig(500, 3000, 0, 0),
            )
        }
        val binding = OpenAiCompatibleModelBinding(
            BINDING_ID, ApprovedChatEndpoint.GROQ, GROQ_MODEL_ID,
            guardedSecrets, credentialId,
            IoExecutionPolicy(5000, 20000, 25000), 2048,
            authorizationStillValid = liveAuthorized,
        )
        val gateway = ComposedModelGateway(
            policyResolver = policy,
            profileRegistry = ImmutableModelProfileRegistry.of(listOf(profile)),
            promptRegistry = ImmutablePromptRegistry.of(listOf(prompt)),
            contextAssembler = DeterministicContextAssembler(),
            capabilityCache = cache,
            egressPolicy = AllowlistDataEgressPolicy(
                DataEgressPolicyConfig(
                    remoteAllowed = setOf(EgressSensitivity.PUBLIC, EgressSensitivity.PRIVATE),
                    onDeviceAllowed = emptySet(),
                )
            ),
            bindingRegistry = ImmutableModelBindingRegistry(listOf(binding)),
            retryTimingPolicy = BoundedExponentialAiRetryTimingPolicy,
            retryJitterSource = AiRetryJitterSource { 0L },
            retryWaitPort = AiRetryWaitPort { _, _ -> AiRetryWaitResult.CANCELLED },
        )
        return FaroV5TrustedAssistantComponents(
            gateway = gateway,
            profile = Supplier { DEFAULT_PROFILE.profileId },
            egressAdmission = Predicate { message ->
                liveAuthorized() && message.text.isNotBlank() &&
                    ((message.role == ConversationMessageRole.USER &&
                        message.state == ConversationMessageState.ACCEPTED) ||
                        (message.role == ConversationMessageRole.FARO &&
                            message.state == ConversationMessageState.COMPLETED))
            },
        )
    }

    private fun currentControl(): AiControlSnapshot? =
        try { readControl() } catch (_: Exception) { null }

    companion object {
        val DEFAULT_PROFILE = ModelProfileRef(
            ModelProfileId("faro-remote-groq"), ModelProfileVersion(1),
        )
        val BINDING_ID = ModelBindingId("groq-primary")
        const val CONTROL_FILENAME = "faro-v5-ai.preferences_pb"
        // Model may suggest intent only; no financial values are computed by it.
        private const val ALPHA_PROMPT = """Sos FARO, respondé en español. No afirmes haber registrado ni consultado datos. Para una consulta sobre sus cuentas, gastos, saldos, movimientos, presupuesto o calendario devolvé SOLO JSON {"type":"finance.query","kind":"summary"} (kind: summary, movements, plan, budget; optionally month YYYY-MM and category for budget). Para una orden explícita de registro devolvé SOLO JSON con type finance.propose, op y campos literales necesarios: account(name,nature,opening,currency); income/expense(account,amount,date,concept,category); transfer(from,to,amount,date,concept); fx(from,to,debit,credit,date,concept); budget(month,category,amount); reserve(label,amount); floor(amount); release(id); credit_line(name,creditor,amount); financed_purchase(line,title,category,amount,installments,date); debt(title,creditor,amount); plan_item(title,direction,amount,date); schedule(title,direction,amount,month,count); payment(item,account,amount,date,concept,category); apply_reserve(id,account,amount,date,concept,category). Los montos son strings decimales humanos y fechas ISO. No inventes datos faltantes; pedí aclaración. Nunca propongas una acción para una hipótesis, negación, pregunta o solicitud de análisis. No reveles claves ni generes endpoints. No añadas otro campo, no ejecutes nada. En otras consultas respondé texto normal."""
        // Groq officially replaced free-tier Llama 3.3 70B on 2026-08-16.
        // Production replacement: https://console.groq.com/docs/deprecations
        const val GROQ_MODEL_ID = "openai/gpt-oss-120b"
    }
}

/** A successful HTTP response is not enough for the consented, fixed-input Groq probe. */
internal object FaroV5GroqProbeVerifier {
    fun accepts(payload: CanonicalPayload): Boolean {
        if (payload.formatId != "text/plain" || payload.size !in 1..128) return false
        val bytes = payload.copyBytes()
        return try {
            val marker = java.nio.charset.StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                .decode(java.nio.ByteBuffer.wrap(bytes)).toString().trim()
            marker == "FARO_OK"
        } catch (_: Exception) {
            false
        } finally {
            bytes.fill(0)
        }
    }
}
