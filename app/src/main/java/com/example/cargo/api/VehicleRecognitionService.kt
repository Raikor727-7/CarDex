package com.example.cargo.api

import com.example.cargo.model.AbandonmentLook
import com.example.cargo.model.Car
import com.example.cargo.model.RecognitionConfidence
import com.example.cargo.model.RecognitionStatus
import com.example.cargo.model.VehicleRecognition
import com.example.cargo.util.decodePreview
import com.google.firebase.Firebase
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import java.io.File
import org.json.JSONObject

/** Reconhecimento multimodal opcional usando Firebase AI Logic + Gemini Developer API. */
class VehicleRecognitionService {
    suspend fun recognize(photo: File, catalog: List<Car>, checkAbandonment: Boolean = false): VehicleRecognition {
        require(photo.exists() && photo.length() > 0) { "A fotografia não foi encontrada." }
        val bitmap = decodePreview(photo, 1280)
            ?: error("Não foi possível preparar a fotografia para análise.")
        try {
            val catalogText = catalog.joinToString("\n") {
                "id=${it.id}; marca=${it.brandId}; nome=${it.name}; aliases=${it.aliases.joinToString(",")}"
            }
            val abandonExtra = if (checkAbandonment) {
                "Inclua também no JSON o campo abandonmentLook (LIKELY, UNCLEAR ou UNLIKELY) e o campo abandonmentNotes (1 a 3 sinais visíveis, em português curto). Avalie só o estado visível do veículo. LIKELY: há sinais claros de abandono, como pneus murchos ou sem rodas, ferrugem avançada, vidros quebrados ou faltando, portas, capô ou para-choques faltando, carroceria muito amassada ou queimada, lona apodrecida, folhas, poeira ou sujeira espessa acumuladas, mato crescendo ao redor ou sobre o carro. UNCLEAR: só sinais fracos (apenas sujo ou apenas velho). UNLIKELY: o carro parece conservado e em uso, mesmo que esteja estacionado. Um carro apenas estacionado, velho ou sujo NÃO basta para LIKELY."
            } else {
                ""
            }
            val prompt = content {
                image(bitmap)
                text(
                    """Você classifica fotografias de veículos para o CarDex. Considere somente o que é visível.
                    |Catálogo oficial disponível (não invente IDs):
                    |$catalogText
                    |
                    |Responda somente um objeto JSON válido, sem markdown:
                    |{"isVehicle":true,"isRealPhoto":true,"photoQuality":"GOOD|TOO_FAR|PARTIAL|BAD_ANGLE","brandId":"slug-da-marca-ou-null","carId":"slug-exato-do-catalogo-ou-null","status":"IDENTIFIED|BRAND_ONLY|UNKNOWN_VEHICLE|NOT_A_VEHICLE|NEEDS_REVIEW","confidence":"LOW|MEDIUM|HIGH","guessModel":"palpite-do-modelo-ou-null","explanation":"frase curta em português"}
                    |
                    |$abandonExtra
                    |
                    |Qualidade da foto (campo photoQuality). Muitos modelos da mesma marca são parecidos de frente e de trás, então só aceite fotos em que o carro aparece INTEIRO e de perto:
                    |- GOOD: o veículo aparece inteiro (da frente à traseira, sem cortes) e ocupa a maior parte do quadro (pelo menos cerca de 60% da largura da foto), visto de lado ou em diagonal (3/4), mostrando ao menos uma lateral completa.
                    |- TOO_FAR: o veículo está pequeno ou distante no quadro (menos de cerca de 60% da largura da foto) ou há muito cenário ao redor.
                    |- PARTIAL: parte do veículo está cortada, tampada por outro objeto ou fora do enquadramento.
                    |- BAD_ANGLE: só dá para ver a frente ou só a traseira (foto de frente pura ou de trás pura), sem a lateral do carro.
                    |Se photoQuality não for GOOD, não identifique o modelo: use carId null, status NEEDS_REVIEW e explique em uma frase curta, em português, o que o usuário deve ajustar. Só use confidence HIGH quando enxergar detalhes distintivos (faróis, lanternas, grade, proporções, linhas da carroceria); com dúvida entre modelos parecidos, use MEDIUM ou LOW.
                    |
                    |Regras: isRealPhoto deve ser false se a imagem for uma foto de TELA (celular, monitor, TV, notebook), foto de foto impressa, revista, pôster, desenho, ilustração, jogo/vídeo game, miniatura/brinquedo ou imagem claramente gerada por computador. Sinais: padrão de pixels/moiré, bordas de tela ou moldura, reflexo de vidro de tela, perspectiva totalmente plana. Só use true se parecer um veículo real fotografado diretamente. carId deve ser um ID exato do catálogo ou null. Só escolha carId quando tiver confiança MEDIUM ou HIGH; na dúvida use UNKNOWN_VEHICLE. Se for veículo real fora do catálogo, use UNKNOWN_VEHICLE, carId null e preencha guessModel com seu melhor palpite do nome do modelo (texto livre) ou null. Se reconhecer a marca mas não o modelo, use BRAND_ONLY e brandId como slug simples. Se não conseguir decidir se é carro, use NEEDS_REVIEW. Se claramente não for veículo, use NOT_A_VEHICLE. Não leia placas, não identifique pessoas e não afirme que a foto é autêntica ou que o veículo está fisicamente no local.
                    """.trimMargin()
                )
            }
            val response = generateWithFallback(prompt)
            val raw = response.text?.trim().orEmpty()
            require(raw.isNotBlank()) { "A IA não retornou uma classificação." }
            val start = raw.indexOf('{')
            val end = raw.lastIndexOf('}')
            require(start >= 0 && end > start) { "A resposta da IA não veio em JSON válido." }
            val json = JSONObject(raw.substring(start, end + 1))
            val isVehicle = json.optBoolean("isVehicle", false)
            val isRealPhoto = json.optBoolean("isRealPhoto", true)
            val returnedCarId = json.optString("carId").takeIf { it.isNotBlank() && it != "null" }
            val candidateCar = catalog.firstOrNull { it.id == returnedCarId }
            val rawBrand = json.optString("brandId").takeIf { it.isNotBlank() && it != "null" }
            val brandId = rawBrand?.takeIf { it.matches(Regex("^[a-z0-9-]{2,40}$")) }
            val confidence = runCatching {
                RecognitionConfidence.valueOf(json.optString("confidence", "LOW").uppercase())
            }.getOrDefault(RecognitionConfidence.LOW)
            val photoQuality = json.optString("photoQuality", "GOOD").uppercase()
            val goodPhoto = photoQuality == "GOOD"
            val validCar = candidateCar?.takeIf { confidence != RecognitionConfidence.LOW && goodPhoto }
            val guess = json.optString("guessModel").takeIf { it.isNotBlank() && it != "null" }?.take(80)
            val requestedStatus = json.optString("status", "").uppercase()
            val status = when {
                !isRealPhoto -> RecognitionStatus.NOT_A_VEHICLE
                requestedStatus == "NOT_A_VEHICLE" || !isVehicle && requestedStatus != "NEEDS_REVIEW" -> RecognitionStatus.NOT_A_VEHICLE
                !goodPhoto -> RecognitionStatus.BAD_PHOTO
                requestedStatus == "NEEDS_REVIEW" -> RecognitionStatus.NEEDS_REVIEW
                validCar != null -> RecognitionStatus.IDENTIFIED
                brandId != null -> RecognitionStatus.BRAND_ONLY
                isVehicle -> RecognitionStatus.UNKNOWN_VEHICLE
                else -> RecognitionStatus.NEEDS_REVIEW
            }
            val look = if (checkAbandonment) {
                runCatching { AbandonmentLook.valueOf(json.optString("abandonmentLook", "UNCLEAR").uppercase()) }
                    .getOrDefault(AbandonmentLook.UNCLEAR)
            } else {
                null
            }
            val notes = json.optString("abandonmentNotes", "").takeIf { it != "null" }.orEmpty().take(160)
            return VehicleRecognition(
                // Se o classificador explicitamente rejeitou a imagem, a UI também precisa bloquear o envio.
                isVehicle = isVehicle &&
                    status != RecognitionStatus.NOT_A_VEHICLE &&
                    status != RecognitionStatus.BAD_PHOTO,
                brandId = validCar?.brandId ?: brandId,
                carId = validCar?.id,
                status = status,
                confidence = confidence,
                explanation =
                (if (!isRealPhoto) "Parece uma foto de tela, impressão ou ilustração, não de um veículo real. " else "") +
                    (if (status == RecognitionStatus.BAD_PHOTO) qualityHint(photoQuality) else "") +
                    json.optString("explanation", ""),
                guessModel = if (validCar == null) guess else null,
                abandonmentLook = look,
                abandonmentNotes = notes
            )
        } finally {
            bitmap.recycle()
        }
    }

    private fun qualityHint(photoQuality: String): String = when (photoQuality) {
        "TOO_FAR" -> "O carro está longe demais na foto. "
        "PARTIAL" -> "O carro não aparece inteiro na foto. "
        "BAD_ANGLE" -> "Só aparece a frente ou a traseira do carro. "
        else -> "A foto não está boa para identificar o modelo. "
    }

    /** Tenta o modelo principal e, se ele não existir/estiver indisponível, usa os alternativos. */
    private suspend fun generateWithFallback(
        prompt: com.google.firebase.ai.type.Content
    ): com.google.firebase.ai.type.GenerateContentResponse {
        var last: Exception? = null
        for (name in MODEL_CANDIDATES) {
            try {
                val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                    modelName = name,
                    generationConfig = generationConfig { responseMimeType = "application/json" }
                )
                return model.generateContent(prompt)
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IllegalStateException("Nenhum modelo de IA disponível.")
    }

    private companion object {
        val MODEL_CANDIDATES = listOf("gemini-3.5-flash-lite", "gemini-2.5-flash-lite", "gemini-2.5-flash")
    }
}
