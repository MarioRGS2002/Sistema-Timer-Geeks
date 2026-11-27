package geeks.model;

import java.math.BigDecimal;

/**
 * Tipo de equipamento como está no banco (tabela tipo_equipamento): id, nome e valor da hora.
 * Imutável: um preço novo gera objetos novos ao recarregar a lista de equipamentos.
 *
 * @param categoria só a aparência (ícone e cor), deduzida do nome
 */
public record TipoEquipamento(int idTipo, String nome, BigDecimal valorHora, TipoDispositivo categoria) {
    public TipoEquipamento {
        if (valorHora == null) {
            throw new IllegalArgumentException("Tipo " + nome + " sem valor da hora.");
        }
    }

    public static TipoEquipamento doBanco(int idTipo, String nome, BigDecimal valorHora) {
        return new TipoEquipamento(idTipo, nome, valorHora, TipoDispositivo.doNome(nome));
    }
}
