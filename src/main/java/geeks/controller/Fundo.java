package geeks.controller;

import javax.swing.SwingUtilities;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Consultas ao banco fora da thread da tela (EDT): a janela não congela se o MySQL demorar.
 * Uma única thread de fundo executa as consultas em ordem; o resultado volta para a EDT.
 */
final class Fundo {
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "geeks-banco");
        t.setDaemon(true); // não impede o sistema de fechar
        return t;
    });

    private Fundo() {
    }

    /**
     * Tarefa cujo resultado não pode se perder (ex.: avisos, que ficam marcados no banco ao serem
     * lidos). Enquanto uma estiver rodando, novos pedidos são ignorados (sem duplicar).
     */
    static final class Unica<T> {
        private final java.util.concurrent.atomic.AtomicBoolean rodando = new java.util.concurrent.atomic.AtomicBoolean();

        void pedir(Supplier<T> consulta, Consumer<T> naTela) {
            if (!rodando.compareAndSet(false, true)) {
                return;
            }
            EXECUTOR.execute(() -> {
                try {
                    T resultado = consulta.get();
                    SwingUtilities.invokeLater(() -> {
                        try {
                            naTela.accept(resultado);
                        } finally {
                            rodando.set(false);
                        }
                    });
                } catch (RuntimeException e) {
                    rodando.set(false);
                    SwingUtilities.invokeLater(() -> {
                        throw e;
                    });
                }
            });
        }
    }

    /**
     * Uma atualização de tela (ex.: lista de sessões). Cada pedido ganha um número: se chegar um
     * pedido mais novo antes de o anterior começar, o anterior é pulado; e um resultado antigo
     * nunca sobrescreve um mais novo na tela. Assim não há consultas duplicadas nem tela "voltando".
     */
    static final class Atualizacao<T> {
        private final AtomicInteger geracao = new AtomicInteger();

        /** @param consulta roda na thread de fundo; @param naTela roda na EDT com o resultado */
        void pedir(Supplier<T> consulta, Consumer<T> naTela) {
            int g = geracao.incrementAndGet();
            EXECUTOR.execute(() -> {
                if (g != geracao.get()) {
                    return; // já pediram uma mais nova
                }
                T resultado;
                try {
                    resultado = consulta.get();
                } catch (RuntimeException e) {
                    // erro de banco/permissão: o tratador global (MainGeeks) mostra a mensagem na EDT
                    SwingUtilities.invokeLater(() -> {
                        throw e;
                    });
                    return;
                }
                SwingUtilities.invokeLater(() -> {
                    if (g == geracao.get()) {
                        naTela.accept(resultado);
                    }
                });
            });
        }
    }
}
