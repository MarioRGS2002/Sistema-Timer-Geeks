package geeks.model;

import java.math.BigDecimal;
import java.util.Objects;

/** Equipamento da loja (tabela equipamento) com o tipo dele (preço da hora lido do banco). */
public class Dispositivo {
    private final int idEquipamento;
    private final String nome;
    private final TipoEquipamento tipoEquipamento;

    public Dispositivo(int idEquipamento, String nome, TipoEquipamento tipoEquipamento) {
        this.idEquipamento = idEquipamento;
        this.nome = nome;
        this.tipoEquipamento = Objects.requireNonNull(tipoEquipamento);
    }

    public int getIdEquipamento() {
        return idEquipamento;
    }

    public String getNome() {
        return nome;
    }

    /** Categoria visual (ícone e cor). */
    public TipoDispositivo getTipo() {
        return tipoEquipamento.categoria();
    }

    public TipoEquipamento getTipoEquipamento() {
        return tipoEquipamento;
    }

    /** Valor da hora do tipo quando a lista de equipamentos foi lida. */
    public BigDecimal getValorHora() {
        return tipoEquipamento.valorHora();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Dispositivo && ((Dispositivo) o).idEquipamento == idEquipamento;
    }

    @Override
    public int hashCode() {
        return Objects.hash(idEquipamento);
    }

    @Override
    public String toString() {
        return nome;
    }
}
