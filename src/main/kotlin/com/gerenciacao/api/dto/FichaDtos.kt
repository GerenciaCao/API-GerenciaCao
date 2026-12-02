package com.gerenciacao.api.dto

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

/** Ficha no formato do app (textos como as telas usam). A API converte para os campos tipados do animal. */
data class FichaRequest(
    @field:NotBlank(message = "Informe o nome.") @field:Size(max = 80, message = "Nome muito longo.") val nome: String,
    @field:Size(max = 40, message = "Idade muito longa.") val idade: String = "",
    @field:Size(max = 30, message = "Situação inválida.") val situacao: String = "Disponível",
    @field:Size(max = 20, message = "Espécie inválida.") val especie: String = "",
    @field:Size(max = 20, message = "Sexo inválido.") val sexo: String = "Não informado",
    @field:Size(max = 60, message = "Raça muito longa.") val raca: String = "",
    @field:Size(max = 20, message = "Porte inválido.") val porte: String = "",
    @field:Size(max = 60, message = "Cor muito longa.") val corPelagem: String = "",
    val castrado: Boolean? = null,
    @field:Size(max = 4000, message = "Descrição muito longa.") val sobre: String = "",
    @field:Size(max = 4000, message = "Texto muito longo.") val vacinacoes: String = "",
    @field:Size(max = 4000, message = "Texto muito longo.") val condicoesSaude: String = "",
    @field:Size(max = 4000, message = "Texto muito longo.") val medicamentos: String = "",
    @field:Size(max = 4000, message = "Texto muito longo.") val comportamento: String = "",
    @field:Size(max = 4000, message = "Texto muito longo.") val observacoes: String = "",
    @field:Size(max = 4000, message = "Texto muito longo.") val historicoMedico: String = "",
    @field:Pattern(regexp = "^(https://.{3,500})?$", message = "A foto deve ser um link https://") val fotoUrl: String? = null,
    @field:Pattern(regexp = "^(https://.{3,500})?$", message = "A foto deve ser um link https://") val fotoOriginalUrl: String? = null,
    val arquivado: Boolean = false,
    /** Instante do arquivamento em milissegundos. */
    val arquivadoEm: Long? = null,
    /** dd/MM/yyyy */
    @field:Pattern(regexp = "^([0-9]{2}/[0-9]{2}/[0-9]{4})?$", message = "Data de cadastro inválida.") val dataCadastro: String? = null,
)

data class FichaDto(
    val id: String, val nome: String, val idade: String, val situacao: String, val especie: String, val sexo: String,
    val raca: String, val porte: String, val corPelagem: String, val castrado: Boolean?, val sobre: String,
    val vacinacoes: String, val condicoesSaude: String, val medicamentos: String, val comportamento: String,
    val observacoes: String, val historicoMedico: String, val fotoUrl: String?, val fotoOriginalUrl: String?,
    val arquivado: Boolean, val arquivadoEm: Long?, val dataCadastro: String?,
)
