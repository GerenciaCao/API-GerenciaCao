package com.gerenciacao.api.controller

import com.gerenciacao.api.domain.TipoEvento
import com.gerenciacao.api.dto.EventoDto
import com.gerenciacao.api.dto.EventoRequest
import com.gerenciacao.api.repository.UsuarioRepository
import com.gerenciacao.api.security.UsuarioAutenticado
import com.gerenciacao.api.service.AgendaService
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.*
import java.time.Instant
import java.time.temporal.ChronoUnit

@RestController
@RequestMapping("/api/admin/eventos")
class AdminEventoController(
    private val agenda: AgendaService,
    private val usuarios: UsuarioRepository,
    @Value("\${gerenciacao.plataforma.admins:}") private val plataformaAdmins: String,
) {
    private fun ehAdmin(usuario: UsuarioAutenticado): Boolean {
        val lista = plataformaAdmins.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (lista.isEmpty()) return false
        val emailUsuario = usuarios.findById(usuario.id).orElse(null)?.email?.trim()?.lowercase()
        return emailUsuario != null && lista.any { it == emailUsuario }
    }

    @PostMapping("/seed")
    @ResponseStatus(HttpStatus.CREATED)
    fun seed(
        @AuthenticationPrincipal eu: UsuarioAutenticado,
        @RequestParam(name = "abrigoId", required = false) abrigoId: String?,
    ): List<EventoDto> {
        if (!ehAdmin(eu)) throw AccessDeniedException("Acesso restrito ao administrador da plataforma.")

        val agora = Instant.now()
        val eventos = listOf(
            EventoRequest(
                titulo = "Multirão de Vacinação",
                tipoEvento = TipoEvento.MULTIRAO_VACINACAO,
                dataHoraInicio = agora.plus(2, ChronoUnit.DAYS),
                local = "Praça Central",
                cidade = "São Paulo",
                descricao = "Vacinação gratuita para cães e gatos.",
                publico = true,
            ),
            EventoRequest(
                titulo = "Feira de Adoção",
                tipoEvento = TipoEvento.FEIRA_ADOCAO,
                dataHoraInicio = agora.plus(5, ChronoUnit.DAYS),
                local = "Parque Ibirapuera",
                cidade = "São Paulo",
                descricao = "Venha conhecer seu novo melhor amigo!",
                publico = true,
            ),
        )
        return eventos.map { agenda.criar(eu, it) }
    }
}
