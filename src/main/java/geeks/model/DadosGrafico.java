package geeks.model;

import java.util.List;

/**
 * Dados de um gráfico de linhas, prontos para a tela: rótulos do eixo X (curto e completo, para o
 * balão) e uma ou mais séries. Valor null = ainda não aconteceu (período futuro): a linha para ali.
 *
 * @param unidade como mostrar os valores: {@link Unidade}
 */
public record DadosGrafico(List<String> rotulos, List<String> completos, List<Serie> series, Unidade unidade) {

    /** Uma linha do gráfico. */
    public record Serie(String nome, List<Double> valores) {
    }

    /** Como escrever os números do eixo e do balão. */
    public enum Unidade { MOEDA, HORAS, QUANTIDADE }

    /** true se não há nenhum valor maior que zero (gráfico vazio). */
    public boolean vazio() {
        for (Serie s : series) {
            for (Double v : s.valores()) {
                if (v != null && v > 0) {
                    return false;
                }
            }
        }
        return true;
    }
}
