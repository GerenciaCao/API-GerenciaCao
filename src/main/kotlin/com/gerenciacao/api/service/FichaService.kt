package com.gerenciacao.api.service

import com.gerenciacao.api.domain.*
import com.gerenciacao.api.dto.*
import com.gerenciacao.api.error.NaoEncontradoException
import com.gerenciacao.api.error.RegraNegocioException
import com.gerenciacao.api.repository.*
import com.gerenciacao.api.security.UsuarioAutenticado
import com.gerenciacao.api.upload.CloudinaryProperties
import com.gerenciacao.api.upload.exigirImagemDoAbrigo
import org.springframework.data.domain.Sort
import org.springframework.data.mongodb.core.MongoTemplate
import org.springframework.data.mongodb.core.query.Criteria
import org.springframework.data.mongodb.core.query.Query
import org.springframework.stereotype.Service
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Fichas no formato do app. O app trabalha com uma cópia local e envia cada ficha inteira (PUT idempotente: cria ou atualiza).
 * Ficha arquivada fica inativa (não ocupa vaga) e é apagada de vez depois de 30 dias.
 */
@Service
class FichaService(
    private val animais: AnimalRepository,
    private val animaisRef: AnimalRefRepository,
    private val abrigos: AbrigoRepository,
    private val vacinas: VacinaRepository,
    private val historico: HistoricoRepository,
    private val fotos: FotoRepository,
    private val adocoes: AdocaoRepository,
    private val cloud: CloudinaryProperties,
    private val mongo: MongoTemplate,
) {
    /** Todas as fichas do abrigo (ativas, adotadas e arquivadas), da mais antiga para a mais nova. */
    fun listar(eu: UsuarioAutenticado): List<FichaDto> {
        eu.exigir(Permissao.VER_FICHAS)
        purgarArquivadasVencidas(eu.abrigoId)
        val consulta = Query(Criteria.where("idAbrigo").`is`(eu.abrigoId)).with(Sort.by("dataEntrada")).limit(2000)
        return mongo.find(consulta, Animal::class.java).map { it.paraFicha() }
    }

    /** Cria ou atualiza a ficha com o id escolhido pelo app. */
    fun salvar(eu: UsuarioAutenticado, id: String, req: FichaRequest): FichaDto {
        eu.exigir(Permissao.EDITAR_PRONTUARIOS)
        if (!Regex("^[A-Za-z0-9-]{8,64}$").matches(id)) throw RegraNegocioException("Identificador de ficha inválido.")
        req.fotoUrl?.takeIf { it.isNotBlank() }?.let { cloud.exigirImagemDoAbrigo(eu.abrigoId, it, "animais") }
        req.fotoOriginalUrl?.takeIf { it.isNotBlank() }?.let { cloud.exigirImagemDoAbrigo(eu.abrigoId, it, "animais") }

        val existente = animais.findById(id).orElse(null)
        if (existente != null && existente.abrigoId != eu.abrigoId) throw NaoEncontradoException("Animal não encontrado.")

        val (status, etapa) = statusDaSituacao(req.situacao)
        val ativo = !req.arquivado && status != StatusAnimal.ADOTADO
        if (ativo && existente?.ativo != true) {
            val abrigo = abrigos.findById(eu.abrigoId).orElse(null)
            if (abrigo != null && abrigo.capacidade > 0 && animaisRef.countByAbrigoIdAndAtivo(eu.abrigoId, true) >= abrigo.capacidade) {
                throw RegraNegocioException("O abrigo está na capacidade máxima (${abrigo.capacidade}). Aumente a capacidade em Meu abrigo ou dê baixa em algum bichinho.")
            }
        }

        val agora = Instant.now()
        val base = existente ?: Animal(
            id = id, abrigoId = eu.abrigoId, nome = req.nome.trim(), genero = Genero.NAO_INFORMADO, especie = Especie.NAO_INFORMADA,
            dataEntrada = dataDoApp(req.dataCadastro) ?: agora,
        )
        val salvo = animais.save(
            base.copy(
                nome = req.nome.trim(),
                genero = generoDoApp(req.sexo),
                especie = especieDoApp(req.especie),
                raca = req.raca.trim().ifEmpty { "Não informada" },
                porte = porteDoApp(req.porte),
                castrado = req.castrado ?: false,
                castradoInformado = req.castrado != null,
                status = status,
                etapaAdocao = etapa,
                ativo = ativo,
                inativadoEm = if (status == StatusAnimal.ADOTADO) base.inativadoEm ?: agora else null,
                arquivadoEm = if (req.arquivado) Instant.ofEpochMilli(req.arquivadoEm ?: agora.toEpochMilli()) else null,
                idadeTexto = req.idade.trim(),
                corPelagem = req.corPelagem.trim(),
                descricao = req.sobre.trim(),
                vacinacoesTexto = req.vacinacoes.trim(),
                condicoesSaude = req.condicoesSaude.trim(),
                medicamentos = req.medicamentos.trim(),
                comportamento = req.comportamento.trim(),
                observacoes = req.observacoes.trim(),
                historicoTexto = req.historicoMedico.trim(),
                urlFoto = req.fotoUrl?.trim()?.ifEmpty { null },
                fotoOriginalUrl = req.fotoOriginalUrl?.trim()?.ifEmpty { null },
            ),
        )
        return salvo.paraFicha()
    }

    /** Apaga de vez as fichas arquivadas há mais de 30 dias, com tudo que é delas. */
    private fun purgarArquivadasVencidas(abrigoId: String) {
        val corte = Instant.now().minus(30, ChronoUnit.DAYS)
        mongo.find(Query(Criteria.where("idAbrigo").`is`(abrigoId).and("arquivadoEm").lt(corte)), Animal::class.java).forEach { a ->
            val id = requireNotNull(a.id)
            vacinas.deleteByAnimalId(id)
            historico.deleteByAnimalId(id)
            fotos.deleteByDonoTipoAndDonoId(DonoFoto.ANIMAL, id)
            adocoes.deleteByAnimalId(id)
            animais.delete(a)
        }
    }
}

// ---------------------------------------------------------------- Conversões app <-> API

private val FORMATO_DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy")

private fun dataDoApp(texto: String?): Instant? =
    texto?.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it, FORMATO_DATA).atTime(12, 0).toInstant(ZoneOffset.UTC) }.getOrNull() }

private fun statusDaSituacao(situacao: String): Pair<StatusAnimal, EtapaAdocao?> = when (situacao.trim().lowercase()) {
    "em tratamento" -> StatusAnimal.EM_TRATAMENTO to null
    "adotado" -> StatusAnimal.ADOTADO to null
    "visita marcada" -> StatusAnimal.EM_PROCESSO_ADOCAO to EtapaAdocao.VISITA
    else -> StatusAnimal.DISPONIVEL to null
}

private fun situacaoDoStatus(status: StatusAnimal): String = when (status) {
    StatusAnimal.EM_TRATAMENTO -> "Em tratamento"
    StatusAnimal.ADOTADO -> "Adotado"
    StatusAnimal.EM_PROCESSO_ADOCAO -> "Visita marcada"
    StatusAnimal.DISPONIVEL, StatusAnimal.LAR_TEMPORARIO -> "Disponível"
}

private fun generoDoApp(sexo: String) = when (sexo.trim().lowercase()) {
    "fêmea", "femea" -> Genero.FEMEA
    "macho" -> Genero.MACHO
    else -> Genero.NAO_INFORMADO
}

private fun sexoDoGenero(g: Genero) = when (g) { Genero.FEMEA -> "Fêmea"; Genero.MACHO -> "Macho"; Genero.NAO_INFORMADO -> "Não informado" }

private fun especieDoApp(e: String) = when (e.trim().lowercase()) {
    "cães", "caes", "cão", "cao" -> Especie.CACHORRO
    "gatos", "gato" -> Especie.GATO
    "outros", "outro" -> Especie.OUTRO
    else -> Especie.NAO_INFORMADA
}

private fun especieDoEnum(e: Especie) = when (e) {
    Especie.CACHORRO -> "Cães"; Especie.GATO -> "Gatos"; Especie.OUTRO -> "Outros"; Especie.NAO_INFORMADA -> "Não informada"
}

private fun porteDoApp(p: String) = when (p.trim().lowercase()) {
    "pequeno" -> Porte.PEQUENO
    "médio", "medio" -> Porte.MEDIO
    "grande" -> Porte.GRANDE
    else -> Porte.NAO_INFORMADO
}

private fun porteDoEnum(p: Porte) = when (p) {
    Porte.PEQUENO -> "Pequeno"; Porte.MEDIO -> "Médio"; Porte.GRANDE -> "Grande"; Porte.NAO_INFORMADO -> ""
}

private fun idadeLegivel(nascimento: Instant?): String = idadeEmMeses(nascimento)?.let { m ->
    if (m < 12) (if (m == 1) "1 mês" else "$m meses") else (m / 12).let { if (it == 1) "1 ano" else "$it anos" }
}.orEmpty()

private fun Animal.paraFicha() = FichaDto(
    id = requireNotNull(id), nome = nome, idade = idadeTexto.ifBlank { idadeLegivel(nascimento) }, situacao = situacaoDoStatus(status),
    especie = especieDoEnum(especie), sexo = sexoDoGenero(genero), raca = raca, porte = porteDoEnum(porte), corPelagem = corPelagem,
    castrado = if (castradoInformado) castrado else null, sobre = descricao, vacinacoes = vacinacoesTexto, condicoesSaude = condicoesSaude,
    medicamentos = medicamentos, comportamento = comportamento, observacoes = observacoes, historicoMedico = historicoTexto,
    fotoUrl = urlFoto, fotoOriginalUrl = fotoOriginalUrl, arquivado = arquivadoEm != null, arquivadoEm = arquivadoEm?.toEpochMilli(),
    dataCadastro = FORMATO_DATA.format(dataEntrada.atOffset(ZoneOffset.UTC)),
)
