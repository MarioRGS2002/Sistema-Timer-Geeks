package geeks.model;

import geeks.dados.FuncionarioDAO;
import geeks.dados.Transacao;

import java.util.Locale;
import java.util.Optional;

/**
 * Autenticação dos funcionários pela tabela funcionario (senha_hash em BCrypt).
 * Funcionário inativo (ativo = 0) não entra. Ao autenticar, o funcionário fica no Contexto.
 */
public class LoginModel {
    private final FuncionarioDAO dao = new FuncionarioDAO();

    /**
     * @return o usuário autenticado, ou null se usuário/senha estiverem incorretos
     * @throws IllegalArgumentException se algum campo estiver vazio
     */
    public Usuario autenticar(String login, char[] senha) {
        if (login == null || login.isBlank() || senha == null || senha.length == 0) {
            throw new IllegalArgumentException("Informe usuário e senha.");
        }
        String l = login.trim().toLowerCase(Locale.ROOT);
        Optional<FuncionarioDAO.Registro> reg = Transacao.consultar(c -> dao.buscarAtivo(c, l));
        // confere sempre (mesmo sem usuário), com hash de mesmo custo: o tempo não revela se o login existe
        boolean confere = Senhas.confere(senha, reg.map(r -> r.senhaHash).orElse(Senhas.HASH_FALSO));
        if (reg.isEmpty() || !confere) {
            return null;
        }
        FuncionarioDAO.Registro r = reg.get();
        Usuario u = new Usuario(r.id, r.login, r.nome, Perfil.valueOf(r.cargo));
        Contexto.entrar(u);
        return u;
    }
}
