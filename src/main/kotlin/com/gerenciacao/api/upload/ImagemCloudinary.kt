package com.gerenciacao.api.upload

import com.gerenciacao.api.error.RegraNegocioException

/** Só aceita imagens enviadas pelo app ao Cloudinary deste projeto, na pasta do próprio abrigo (gerenciacao/{abrigo}/{pasta}). */
fun CloudinaryProperties.exigirImagemDoAbrigo(abrigoId: String, url: String, pasta: String) {
    val prefixo = "https://res.cloudinary.com/$cloudName/image/upload/"
    if (cloudName.isBlank() || !url.startsWith(prefixo) || ".." in url || "/gerenciacao/$abrigoId/$pasta/" !in url) {
        throw RegraNegocioException("A imagem precisa ser enviada pelo próprio aplicativo.")
    }
}
