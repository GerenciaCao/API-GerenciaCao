package com.gerenciacao.api.upload

import com.gerenciacao.api.domain.Permissao
import com.gerenciacao.api.error.RegraNegocioException
import com.gerenciacao.api.security.UsuarioAutenticado
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/uploads")
class UploadSignatureController(private val signatureService: CloudinarySignatureService) {
    /**
     * GET /api/uploads/cloudinary-signature?tipo=animais|postagens|moldes|abrigo|membros
     * A pasta é sempre gerenciacao/{idDoAbrigo}/{tipo}. Quem pode enviar cada tipo:
     * animais e postagens = EDITAR_PRONTUARIOS; moldes e abrigo = administrador ou gestor;
     * membros = qualquer membro (a API confere depois se a pessoa pode trocar aquela foto).
     */
    @GetMapping("/cloudinary-signature")
    fun getCloudinarySignature(
        @AuthenticationPrincipal eu: UsuarioAutenticado,
        @RequestParam(name = "tipo", defaultValue = "animais") tipo: String,
    ): ResponseEntity<CloudinarySignatureResponse> {
        when (tipo) {
            "animais", "postagens" -> eu.exigir(Permissao.EDITAR_PRONTUARIOS)
            "moldes", "abrigo" -> eu.exigirGestao()
            "membros" -> Unit
            else -> throw RegraNegocioException("Tipo de upload inválido. Use animais, postagens, moldes, abrigo ou membros.")
        }
        return ResponseEntity.ok(signatureService.generateSignature("gerenciacao/${eu.abrigoId}/$tipo"))
    }
}
