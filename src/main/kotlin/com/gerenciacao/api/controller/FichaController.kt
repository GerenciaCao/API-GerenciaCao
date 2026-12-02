package com.gerenciacao.api.controller

import com.gerenciacao.api.dto.FichaDto
import com.gerenciacao.api.dto.FichaRequest
import com.gerenciacao.api.security.UsuarioAutenticado
import com.gerenciacao.api.service.FichaService
import jakarta.validation.Valid
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.*

/** Fichas no formato do app. A rota literal "/fichas" tem prioridade sobre "/{id}" do AnimalController. */
@RestController
@RequestMapping("/api/animais")
class FichaController(private val fichas: FichaService) {
    /** GET /api/animais/fichas — todas as fichas do abrigo (inclui adotadas e arquivadas). */
    @GetMapping("/fichas")
    fun listar(@AuthenticationPrincipal eu: UsuarioAutenticado): List<FichaDto> = fichas.listar(eu)

    /** PUT /api/animais/{id}/ficha — cria ou atualiza a ficha inteira (o id é escolhido pelo app). */
    @PutMapping("/{id}/ficha")
    fun salvar(
        @AuthenticationPrincipal eu: UsuarioAutenticado,
        @PathVariable("id") id: String,
        @Valid @RequestBody req: FichaRequest,
    ): FichaDto = fichas.salvar(eu, id, req)
}
