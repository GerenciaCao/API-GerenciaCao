package com.gerenciacao.api.service

import com.gerenciacao.api.domain.Animal
import com.gerenciacao.api.domain.CategoriaEstoque
import com.gerenciacao.api.domain.Especie
import com.gerenciacao.api.domain.Porte
import com.gerenciacao.api.dto.ItemPrevisaoDto
import com.gerenciacao.api.dto.PrevisaoInsumosDto
import com.gerenciacao.api.error.RegraNegocioException
import com.gerenciacao.api.repository.EstoqueRepository
import com.gerenciacao.api.security.UsuarioAutenticado
import org.springframework.data.mongodb.core.MongoTemplate
import org.springframework.data.mongodb.core.query.Criteria
import org.springframework.data.mongodb.core.query.Query
import org.springframework.stereotype.Service
import kotlin.math.ceil

@Service
class CalculadoraInsumosService(
    private val estoque: EstoqueRepository,
    private val mongo: MongoTemplate,
) {
    private data class TaxaDiaria(
        val item: String,
        val categoria: CategoriaEstoque,
        val unidade: String,
        val porPorte: Map<Porte, Double>,
    )

    private val taxasCachorro = listOf(
        TaxaDiaria("Ração cães", CategoriaEstoque.RACAO_CACHORRO, "g",
            mapOf(Porte.PEQUENO to 150.0, Porte.MEDIO to 250.0, Porte.GRANDE to 400.0, Porte.NAO_INFORMADO to 250.0)),
        TaxaDiaria("Produtos de limpeza (cães)", CategoriaEstoque.LIMPEZA, "ml",
            mapOf(Porte.PEQUENO to 8.0, Porte.MEDIO to 12.0, Porte.GRANDE to 18.0, Porte.NAO_INFORMADO to 12.0)),
    )
    private val taxasGato = listOf(
        TaxaDiaria("Ração gatos", CategoriaEstoque.RACAO_GATO, "g",
            mapOf(Porte.PEQUENO to 70.0, Porte.MEDIO to 100.0, Porte.GRANDE to 130.0, Porte.NAO_INFORMADO to 100.0)),
        TaxaDiaria("Areia sanitária", CategoriaEstoque.OUTROS, "g",
            mapOf(Porte.PEQUENO to 50.0, Porte.MEDIO to 80.0, Porte.GRANDE to 100.0, Porte.NAO_INFORMADO to 80.0)),
    )
    private val taxasGerais = listOf(
        TaxaDiaria("Medicamentos de manutenção", CategoriaEstoque.MEDICAMENTO, "doses",
            mapOf(Porte.PEQUENO to 0.01, Porte.MEDIO to 0.02, Porte.GRANDE to 0.03, Porte.NAO_INFORMADO to 0.02)),
    )

    fun prever(eu: UsuarioAutenticado, dias: Int): PrevisaoInsumosDto {
        if (dias !in 1..365) throw RegraNegocioException("O período deve ser entre 1 e 365 dias.")
        val consulta = Query(Criteria.where("idAbrigo").`is`(eu.abrigoId).and("ativo").`is`(true))
        val animaisAtivos = mongo.find(consulta, Animal::class.java)
        val itensEstoque = estoque.findByAbrigoIdOrderByItem(eu.abrigoId)

        val grupos = mapOf(
            Especie.CACHORRO to animaisAtivos.filter { it.especie == Especie.CACHORRO },
            Especie.GATO to animaisAtivos.filter { it.especie == Especie.GATO },
        )

        val resultado = mutableListOf<ItemPrevisaoDto>()
        val recomendacoes = mutableListOf<String>()

        fun processar(taxa: TaxaDiaria, animaisDoGrupo: List<Animal>) {
            if (animaisDoGrupo.isEmpty()) return
            val necessario = animaisDoGrupo.sumOf { animal ->
                (taxa.porPorte[animal.porte] ?: taxa.porPorte[Porte.NAO_INFORMADO]!!) * dias
            }
            val itemEstoque = itensEstoque.firstOrNull { it.categoria == taxa.categoria }
            val atual = itemEstoque?.quantidade?.toDouble() ?: 0.0
            val faltando = (necessario - atual).coerceAtLeast(0.0)
            val diasDeEstoque = if (necessario > 0) (atual / (necessario / dias)).toInt() else null
            resultado += ItemPrevisaoDto(
                item = taxa.item, categoria = taxa.categoria,
                quantidadeNecessaria = ceil(necessario), quantidadeAtual = atual,
                unidade = taxa.unidade, faltando = ceil(faltando),
                diasDeEstoqueAtual = diasDeEstoque,
            )
            if (faltando > 0) {
                recomendacoes += "Faltam ${ceil(faltando).toInt()} ${taxa.unidade} de ${taxa.item.lowercase()} para $dias dias."
            }
        }

        taxasCachorro.forEach { processar(it, grupos[Especie.CACHORRO].orEmpty()) }
        taxasGato.forEach { processar(it, grupos[Especie.GATO].orEmpty()) }
        taxasGerais.forEach { processar(it, animaisAtivos) }

        if (animaisAtivos.isEmpty()) recomendacoes += "Cadastre fichas ativas para o cálculo ficar preciso."

        return PrevisaoInsumosDto(
            dias = dias, animaisConsiderados = animaisAtivos.size,
            itens = resultado, recomendacoes = recomendacoes,
        )
    }
}