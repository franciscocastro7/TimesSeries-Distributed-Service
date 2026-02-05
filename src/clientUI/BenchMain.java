package clientUI;

/*
 * PROMPT UTILIZADO PARA GERAÇÃO DO FICHEIRO BenchMain.java (COM APOIO DE IA)
 *
 * “Estou a desenvolver um trabalho prático de Sistemas Distribuídos (Java), com uma arquitetura
 * cliente-servidor baseada em TCP. O sistema possui uma biblioteca de cliente (ClientLIB) com uma
 * classe ClientAPI que expõe as seguintes operações:
 *  - register(user, pass)
 *  - login(user, pass)
 *  - addEvent(product, quantity, price)
 *  - newDay()
 *  - quantitySoldinTheLastDays(product, d)
 *  - volumeSoldinTheLastDays(product, d)
 *  - mediumValueSoldinTheLastDays(product, d)
 *  - maximumValueSoldinTheLastDays(product, d)
 *  - getFilteredEvents(d, List<String> products)
 *
 * O protocolo de comunicação é binário e segue o formato:
 *  [requestId][opcode][payloadLength][payload]
 * existindo uma classe Protocol com os identificadores OPERATION_*.
 *
 * Pretende-se gerar um programa Java denominado clientUI.BenchMain que permita realizar a
 * avaliação de desempenho do sistema. O programa deve:
 *
 * 1) Aceitar argumentos pela linha de comandos, incluindo:
 *    --host, --port, --scenario (A|B|C|D), --clients, --ops,
 *    bem como parâmetros auxiliares (número de produtos, dias, etc.).
 *
 * 2) Implementar os seguintes cenários de teste:
 *    - Cenário A (write-heavy): apenas operações addEvent.
 *    - Cenário B (read-heavy): apenas agregações estatísticas, permitindo comparar
 *      execuções com cache fria (primeira execução) e cache quente (repetição dos mesmos pedidos).
 *    - Cenário C (misto): carga combinada com aproximadamente 70% de addEvent,
 *      25% de agregações e 5% de getFilteredEvents.
 *    - Cenário D (robustez): execução do cenário C em simultâneo com um cliente mal-comportado
 *      que envia múltiplos pedidos getFilteredEvents mas não consome as respostas do servidor,
 *      simulando um cliente que não lê replies.
 *
 * 3) Criar múltiplos clientes concorrentes (threads), cada um com a sua própria ligação,
 *    medindo métricas de desempenho como:
 *    - número de operações bem-sucedidas e falhadas,
 *    - throughput (operações por segundo),
 *    - latência média,
 *    - percentis p95 e p99,
 *    - latência máxima.
 *
 *
 * O código gerado deverá ser autocontido, compatível com o projeto existente,
 * e servir de base para a realização e análise dos testes de desempenho descritos no relatório.”
 *
 * Nota: O código produzido com apoio de IA foi posteriormente revisto, adaptado e integrado
 * pela equipa, garantindo conformidade com o protocolo definido e com os objetivos do trabalho.
 */


import clientLIB.ClientAPI;
import common.Protocol;

import java.io.*;
import java.net.Socket;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;


public class BenchMain {

    // ---------- CLI args ----------
    static class Args {
        String host = "127.0.0.1";
        int port = 12345;

        String scenario = "A";        // A, B, C, D
        int clients = 8;
        int opsPerClient = 20000;

        int products = 200;           // P0..P199
        int queryProducts = 50;       // subset usado nas agregações
        int maxDays = 7;              // d em [1..maxDays]
        int filterListSize = 30;

        int prefillEvents = 50000;   // para preparar histórico
        int prefillDays = 5;          // quantos newDay() para “fechar” dias

        int badSeconds = 30;          // no cenário D: quanto tempo o bad client corre
        int badDelayMs = 0;           // no cenário D: delay entre requests do bad client

        boolean verbose = false;
    }

    // ---------- Stats ----------
    static class LatencyStats {
        final ArrayList<Double> ms = new ArrayList<>();
        long ok = 0;
        long err = 0;
        long total = 0;

        void add(boolean success, double latencyMs) {
            total++;
            if (success) ok++;
            else err++;
            ms.add(latencyMs);
        }

        void mergeFrom(LatencyStats other) {
            this.ok += other.ok;
            this.err += other.err;
            this.total += other.total;
            this.ms.addAll(other.ms);
        }

        String summary(long elapsedMs) {
            double mean = mean(ms);
            double p95 = percentile(ms, 95);
            double p99 = percentile(ms, 99);
            double max = ms.stream().mapToDouble(x -> x).max().orElse(0.0);

            double opsPerSec = (elapsedMs > 0) ? (1000.0 * ok / elapsedMs) : 0.0;

            return String.format(Locale.US,
                    "ok=%d err=%d total=%d | ops/s=%.1f | mean=%.2fms p95=%.2fms p99=%.2fms max=%.2fms",
                    ok, err, total, opsPerSec, mean, p95, p99, max);
        }

        static double mean(List<Double> v) {
            if (v.isEmpty()) return 0.0;
            double s = 0.0;
            for (double x : v) s += x;
            return s / v.size();
        }

        static double percentile(List<Double> v, int p) {
            if (v.isEmpty()) return 0.0;
            ArrayList<Double> a = new ArrayList<>(v);
            a.sort(Double::compareTo);
            int idx = (int) Math.ceil((p / 100.0) * a.size()) - 1;
            if (idx < 0) idx = 0;
            if (idx >= a.size()) idx = a.size() - 1;
            return a.get(idx);
        }
    }

    // ---------- Utilities ----------
    static Args parseArgs(String[] argv) {
        Args a = new Args();
        for (int i = 0; i < argv.length; i++) {
            String k = argv[i];
            String v = (i + 1 < argv.length) ? argv[i + 1] : null;

            switch (k) {
                case "--host": a.host = v; i++; break;
                case "--port": a.port = Integer.parseInt(v); i++; break;
                case "--scenario": a.scenario = v.toUpperCase(); i++; break;
                case "--clients": a.clients = Integer.parseInt(v); i++; break;
                case "--ops": a.opsPerClient = Integer.parseInt(v); i++; break;

                case "--products": a.products = Integer.parseInt(v); i++; break;
                case "--queryProducts": a.queryProducts = Integer.parseInt(v); i++; break;
                case "--maxDays": a.maxDays = Integer.parseInt(v); i++; break;
                case "--filterListSize": a.filterListSize = Integer.parseInt(v); i++; break;

                case "--prefillEvents": a.prefillEvents = Integer.parseInt(v); i++; break;
                case "--prefillDays": a.prefillDays = Integer.parseInt(v); i++; break;

                case "--badSeconds": a.badSeconds = Integer.parseInt(v); i++; break;
                case "--badDelayMs": a.badDelayMs = Integer.parseInt(v); i++; break;

                case "--verbose": a.verbose = true; break;

                default:
                    // ignora
                    break;
            }
        }
        return a;
    }

    static String userFor(int clientId) { return "bench_u" + clientId; }
    static String passFor(int clientId) { return "pass" + clientId; }
    static String productName(int idx) { return "P" + idx; }

    static int rndInt(int lo, int hiInclusive) {
        return ThreadLocalRandom.current().nextInt(lo, hiInclusive + 1);
    }

    static double rndPrice() { return 0.5 + ThreadLocalRandom.current().nextDouble() * 50.0; }
    static int rndQty() { return rndInt(1, 5); }

    static List<String> buildFixedProductSubset(int n, int maxProducts) {
        ArrayList<String> l = new ArrayList<>();
        for (int i = 0; i < n; i++) l.add(productName(i % maxProducts));
        return l;
    }

    static void ensureAuth(ClientAPI api, int clientId) throws Exception {
        String u = userFor(clientId);
        String p = passFor(clientId);
        api.register(u, p); // se já existir, devolve false — ok
        boolean ok = api.login(u, p);
        if (!ok) throw new RuntimeException("Login falhou para " + u);
    }

    // ---------- Prefill ----------
    static void prefillHistory(Args a) throws Exception {
        System.out.println("== Prefill: events=" + a.prefillEvents + ", days=" + a.prefillDays + " ==");
        ClientAPI api = new ClientAPI(a.host, a.port);
        ensureAuth(api, 0);

        for (int i = 0; i < a.prefillEvents; i++) {
            String prod = productName(rndInt(0, a.products - 1));
            api.addEvent(prod, rndQty(), rndPrice());
        }

        for (int d = 0; d < a.prefillDays; d++) {
            api.newDay();
        }

        api.close();
        System.out.println("Prefill OK.");
    }

    // ---------- Workloads ----------
    enum OpKind { ADD, QTY, VOL, AVG, MAX, FILTER }

    static OpKind pickOpForScenarioC() {
        int r = rndInt(1, 100);
        if (r <= 70) return OpKind.ADD;
        if (r <= 95) {
            int x = rndInt(1, 4);
            if (x == 1) return OpKind.QTY;
            if (x == 2) return OpKind.VOL;
            if (x == 3) return OpKind.AVG;
            return OpKind.MAX;
        }
        return OpKind.FILTER;
    }

    static OpKind pickAggOnly() {
        int x = rndInt(1, 4);
        if (x == 1) return OpKind.QTY;
        if (x == 2) return OpKind.VOL;
        if (x == 3) return OpKind.AVG;
        return OpKind.MAX;
    }

    static void doOp(ClientAPI api, Args a, OpKind k, List<String> aggProductsSubset) throws Exception {
        switch (k) {
            case ADD: {
                String prod = productName(rndInt(0, a.products - 1));
                api.addEvent(prod, rndQty(), rndPrice());
                break;
            }
            case QTY: {
                String prod = aggProductsSubset.get(rndInt(0, aggProductsSubset.size() - 1));
                int d = rndInt(1, a.maxDays);
                api.quantitySoldinTheLastDays(prod, d);
                break;
            }
            case VOL: {
                String prod = aggProductsSubset.get(rndInt(0, aggProductsSubset.size() - 1));
                int d = rndInt(1, a.maxDays);
                api.volumeSoldinTheLastDays(prod, d);
                break;
            }
            case AVG: {
                String prod = aggProductsSubset.get(rndInt(0, aggProductsSubset.size() - 1));
                int d = rndInt(1, a.maxDays);
                api.mediumValueSoldinTheLastDays(prod, d);
                break;
            }
            case MAX: {
                String prod = aggProductsSubset.get(rndInt(0, aggProductsSubset.size() - 1));
                int d = rndInt(1, a.maxDays);
                api.maximumValueSoldinTheLastDays(prod, d);
                break;
            }
            case FILTER: {
                int d = rndInt(1, a.maxDays);
                ArrayList<String> prods = new ArrayList<>();
                for (int i = 0; i < a.filterListSize; i++) {
                    prods.add(productName(rndInt(0, a.products - 1)));
                }
                api.getFilteredEvents(d, prods);
                break;
            }
        }
    }

    interface ScenarioRunner {
        void run(ClientAPI api, Args a, LatencyStats stats, int clientId) throws Exception;
    }

    static LatencyStats runScenario(final Args a, final String label, final ScenarioRunner runner) throws Exception {
        System.out.println("\n== Scenario " + label + " | clients=" + a.clients + " ops/client=" + a.opsPerClient + " ==");

        final CountDownLatch ready = new CountDownLatch(a.clients);
        final CountDownLatch start = new CountDownLatch(1);
        final CountDownLatch done  = new CountDownLatch(a.clients);

        final LatencyStats global = new LatencyStats();

        final Lock statsLock = new ReentrantLock();

        for (int c = 0; c < a.clients; c++) {
            final int cid = c + 1;
            new Thread(() -> {
                LatencyStats local = new LatencyStats();
                try {
                    ClientAPI api = new ClientAPI(a.host, a.port);
                    ensureAuth(api, cid);

                    ready.countDown();
                    start.await();

                    runner.run(api, a, local, cid);

                    api.close();
                } catch (Exception e) {
                    // conta como erro global mínimo
                    local.err++;
                    local.total++;
                } finally {
                    // Agregar estatísticas de forma segura
                    statsLock.lock();
                    try {
                        global.mergeFrom(local);
                    } finally {
                        statsLock.unlock();
                    }
                    done.countDown();
                }
            }).start();
        }

        ready.await();
        long t0 = System.currentTimeMillis();
        start.countDown();
        done.await();
        long t1 = System.currentTimeMillis();

        long elapsed = (t1 - t0);
        System.out.println(global.summary(elapsed));
        return global;
    }

    // ---------- Robustness: bad client ----------
    static Thread startBadClient(Args a) {
        Thread t = new Thread(() -> {
            try (Socket s = new Socket(a.host, a.port)) {
                DataOutputStream out = new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));

                sendRegister(out, 9001, "bad", "bad");
                sendLogin(out, 9002, "bad", "bad");

                long end = System.currentTimeMillis() + (a.badSeconds * 1000L);
                int rid = 9100;

                ArrayList<String> prods = new ArrayList<>();
                for (int i = 0; i < Math.max(50, a.filterListSize * 2); i++) {
                    prods.add(productName(i % a.products));
                }

                while (System.currentTimeMillis() < end) {
                    sendFilterEvents(out, rid++, 1, prods);
                    if (a.badDelayMs > 0) Thread.sleep(a.badDelayMs);
                }
            } catch (Exception ignored) {
                // ok para o teste
            }
        });
        t.setDaemon(true);
        t.start();
        return t;
    }

    static void sendFrame(DataOutputStream out, int reqId, int opcode, byte[] payload) throws IOException {
        out.writeInt(reqId);
        out.writeInt(opcode);
        out.writeInt(payload.length);
        if (payload.length > 0) out.write(payload);
        out.flush();
    }

    static void sendRegister(DataOutputStream out, int reqId, String u, String p) throws IOException {
        ByteArrayOutputStream bout = new ByteArrayOutputStream();
        DataOutputStream dout = new DataOutputStream(bout);
        dout.writeUTF(u);
        dout.writeUTF(p);
        dout.flush();
        sendFrame(out, reqId, Protocol.OPERATION_REGISTER, bout.toByteArray());
    }

    static void sendLogin(DataOutputStream out, int reqId, String u, String p) throws IOException {
        ByteArrayOutputStream bout = new ByteArrayOutputStream();
        DataOutputStream dout = new DataOutputStream(bout);
        dout.writeUTF(u);
        dout.writeUTF(p);
        dout.flush();
        sendFrame(out, reqId, Protocol.OPERATION_LOGIN, bout.toByteArray());
    }

    static void sendFilterEvents(DataOutputStream out, int reqId, int d, List<String> products) throws IOException {
        ByteArrayOutputStream bout = new ByteArrayOutputStream();
        DataOutputStream dout = new DataOutputStream(bout);
        dout.writeInt(d);
        dout.writeInt(products.size());
        for (String p : products) dout.writeUTF(p);
        dout.flush();
        sendFrame(out, reqId, Protocol.OPERATION_GET_FILTERED_EVENTS, bout.toByteArray());
    }

    // ---------- Main ----------
    public static void main(String[] argv) throws Exception {
        Args a = parseArgs(argv);

        System.out.println("BenchMain: scenario=" + a.scenario + " host=" + a.host + " port=" + a.port);

        if (a.scenario.equals("B") || a.scenario.equals("C") || a.scenario.equals("D")) {
            prefillHistory(a);
        }

        final List<String> aggSubset = buildFixedProductSubset(Math.max(1, a.queryProducts), a.products);

        switch (a.scenario) {
            case "A": {
                runScenario(a, "A(write-heavy)", (api, aa, st, cid) -> {
                    for (int i = 0; i < aa.opsPerClient; i++) {
                        long t0 = System.nanoTime();
                        boolean ok = true;
                        try { doOp(api, aa, OpKind.ADD, aggSubset); }
                        catch (Exception e) { ok = false; }
                        long t1 = System.nanoTime();
                        st.add(ok, (t1 - t0) / 1e6);
                    }
                });
                break;
            }
            case "B": {
                System.out.println("\n-- B1: cold cache (primeira execução das agregações) --");
                runScenario(a, "B1(cold-cache)", (api, aa, st, cid) -> {
                    for (int i = 0; i < aa.opsPerClient; i++) {
                        OpKind k = pickAggOnly();
                        long t0 = System.nanoTime();
                        boolean ok = true;
                        try { doOp(api, aa, k, aggSubset); }
                        catch (Exception e) { ok = false; }
                        long t1 = System.nanoTime();
                        st.add(ok, (t1 - t0) / 1e6);
                    }
                });

                System.out.println("\n-- B2: hot cache (repetição) --");
                runScenario(a, "B2(hot-cache)", (api, aa, st, cid) -> {
                    for (int i = 0; i < aa.opsPerClient; i++) {
                        OpKind k = pickAggOnly();
                        long t0 = System.nanoTime();
                        boolean ok = true;
                        try { doOp(api, aa, k, aggSubset); }
                        catch (Exception e) { ok = false; }
                        long t1 = System.nanoTime();
                        st.add(ok, (t1 - t0) / 1e6);
                    }
                });
                break;
            }
            case "C": {
                runScenario(a, "C(mix 70/30)", (api, aa, st, cid) -> {
                    for (int i = 0; i < aa.opsPerClient; i++) {
                        OpKind k = pickOpForScenarioC();
                        long t0 = System.nanoTime();
                        boolean ok = true;
                        try { doOp(api, aa, k, aggSubset); }
                        catch (Exception e) { ok = false; }
                        long t1 = System.nanoTime();
                        st.add(ok, (t1 - t0) / 1e6);
                    }
                });
                break;
            }
            case "D": {
                System.out.println("A arrancar bad client (não lê respostas) por " + a.badSeconds + "s...");
                startBadClient(a);

                runScenario(a, "D(robust + mix)", (api, aa, st, cid) -> {
                    for (int i = 0; i < aa.opsPerClient; i++) {
                        OpKind k = pickOpForScenarioC();
                        long t0 = System.nanoTime();
                        boolean ok = true;
                        try { doOp(api, aa, k, aggSubset); }
                        catch (Exception e) { ok = false; }
                        long t1 = System.nanoTime();
                        st.add(ok, (t1 - t0) / 1e6);
                    }
                });
                break;
            }
            default:
                System.out.println("Scenario inválido. Usa --scenario A|B|C|D");
        }
    }
}
