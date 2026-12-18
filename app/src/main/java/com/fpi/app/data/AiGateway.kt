package com.fpi.app.data

import com.fpi.engine.assistant.AssistantContext
import com.fpi.engine.assistant.AssistantEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AiReply(val text: String, val source: String)

/**
 * Assistant FPI : moteur déterministe exécuté entièrement sur l'appareil.
 * Aucun serveur, aucune connexion réseau, aucune clé d'API.
 */
class AiGateway {
    suspend fun ask(question: String, ctx: AssistantContext): AiReply =
        withContext(Dispatchers.Default) { AiReply(AssistantEngine.answer(question, ctx).asText(), "Assistant FPI (sur l'appareil)") }
}
