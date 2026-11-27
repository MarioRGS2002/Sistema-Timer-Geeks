package geeks.model;

/**
 * Operação recusada por regra de negócio (mensagem pronta para mostrar ao atendente), por exemplo
 * "essa sessão já foi encerrada" ou "o dispositivo já está em uso".
 *
 * Padrão de erros do sistema:
 * <ul>
 *   <li>{@link IllegalArgumentException}: dado digitado inválido (CPF, data, valor...);</li>
 *   <li>{@code RegraNegocioException}: a regra não permite (estado atual dos dados);</li>
 *   <li>{@code SecurityException}: falta de permissão (ex.: só o gerente);</li>
 *   <li>{@code geeks.dados.ErroBanco}: falha de infraestrutura (conexão, permissão do MySQL, banco).</li>
 * </ul>
 * Estende IllegalStateException para as telas que já tratam esse tipo continuarem funcionando.
 */
public class RegraNegocioException extends IllegalStateException {
    public RegraNegocioException(String mensagem) {
        super(mensagem);
    }

    public RegraNegocioException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
