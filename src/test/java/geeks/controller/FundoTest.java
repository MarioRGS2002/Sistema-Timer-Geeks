package geeks.controller;

import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sem banco: consultas em fundo entregam na EDT e resultado antigo não sobrescreve o novo. */
class FundoTest {

    @Test
    void entregaNaEdtSoOResultadoMaisNovo() throws Exception {
        Fundo.Atualizacao<String> a = new Fundo.Atualizacao<>();
        List<String> naTela = new CopyOnWriteArrayList<>();
        List<Boolean> naEdt = new CopyOnWriteArrayList<>();
        CountDownLatch segura = new CountDownLatch(1);
        CountDownLatch fim = new CountDownLatch(1);
        // 1º pedido fica preso na consulta; 2º e 3º chegam enquanto isso
        a.pedir(() -> {
            esperar(segura);
            return "velho";
        }, r -> {
            naTela.add(r);
            naEdt.add(SwingUtilities.isEventDispatchThread());
        });
        a.pedir(() -> "do meio", naTela::add);
        a.pedir(() -> "novo", r -> {
            naTela.add(r);
            naEdt.add(SwingUtilities.isEventDispatchThread());
            fim.countDown();
        });
        segura.countDown();
        assertTrue(fim.await(5, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> { }); // esvazia a fila da EDT
        assertEquals(List.of("novo"), naTela, "o velho e o do meio são descartados");
        assertEquals(List.of(true), naEdt);
    }

    @Test
    void unicaNaoDuplicaENaoPerdeResultado() throws Exception {
        Fundo.Unica<Integer> u = new Fundo.Unica<>();
        List<Integer> naTela = new CopyOnWriteArrayList<>();
        CountDownLatch segura = new CountDownLatch(1);
        CountDownLatch fim = new CountDownLatch(1);
        u.pedir(() -> {
            esperar(segura);
            return 1;
        }, r -> {
            naTela.add(r);
            fim.countDown();
        });
        u.pedir(() -> 2, naTela::add); // ignorado: o primeiro ainda roda
        segura.countDown();
        assertTrue(fim.await(5, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> { });
        assertEquals(List.of(1), naTela);
    }

    private static void esperar(CountDownLatch l) {
        try {
            l.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
