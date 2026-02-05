package clientUI;

import clientLIB.ClientAPI;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class ClientUI {

    private static int readInt(Scanner sc, String prompt) {
        while (true) {
            System.out.print(prompt);
            String s = sc.nextLine().trim();
            try {
                return Integer.parseInt(s);
            } catch (NumberFormatException e) {
                System.out.println("Valor inválido");
            }
        }
    }

    private static double readDouble(Scanner sc, String prompt) {
        while (true) {
            System.out.print(prompt);
            String s = sc.nextLine().trim().replace(',', '.');
            try {
                return Double.parseDouble(s);
            } catch (NumberFormatException e) {
                System.out.println("Valor inválido");
            }
        }
    }

    private static String readNonEmpty(Scanner sc, String prompt) {
        while (true) {
            System.out.print(prompt);
            String s = sc.nextLine().trim();
            if (!s.isEmpty()) return s;
            System.out.println("Não pode ser vazio");
        }
    }

    private static List<String> readProductsList(Scanner sc) {
        int n = readInt(sc, "Quantos produtos? ");
        List<String> products = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            products.add(readNonEmpty(sc, "Produto " + (i + 1) + ": "));
        }
        return products;
    }

    private static void printMenu(boolean authed, boolean isAdmin) {
        System.out.println("\n=======================================");
        System.out.println("Base de dados para Séries Temporais");
        System.out.println("=======================================");
        if (!authed) {
            System.out.println("1) Register");
            System.out.println("2) Login");
            System.out.println("0) Exit");
        } else {
            System.out.println("1) Add Event (venda)");
            if (isAdmin) System.out.println("2) New Day");
            System.out.println("3) Get Today Events");
            System.out.println("4) Aggregation (last d days)");
            System.out.println("5) Filter Events (dayOffset + products)");
            System.out.println("6) Wait Simultaneous Sales (p1,p2)");
            System.out.println("7) Wait Consecutive Sales (n)");
            System.out.println("8) Logout");
            System.out.println("0) Exit");
        }
    }

    public static void main(String[] args) {
        String host = (args.length >= 1) ? args[0] : "localhost";
        int port = (args.length >= 2) ? Integer.parseInt(args[1]) : 12345;

        try (Scanner sc = new Scanner(System.in)) {

            ClientAPI api = new ClientAPI(host, port);
            boolean authed = false;

            boolean isAdmin = false;
            String currentUser = null;

            // Guardar threads lançadas para poder ver concorrência
            List<Thread> runningThreads = new ArrayList<>();

            while (true) {

                try {
                    Thread.sleep(2000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                printMenu(authed, isAdmin);
                int op = readInt(sc, "Escolhe: ");

                if (!authed) {
                    if (op == 0) break;

                    if (op == 1) { // register
                        String u = readNonEmpty(sc, "Username: ");
                        String p = readNonEmpty(sc, "Password: ");

                        Thread t = new Thread(() -> {
                            try {
                                boolean ok = api.register(u, p);
                                System.out.println(ok ? "[OK] Registo efetuado" : "[ERR] Registo falhou");
                            } catch (IOException | InterruptedException e) {
                                System.out.println("[ERR] Register: " + e.getMessage());
                                Thread.currentThread().interrupt();
                            }
                        });
                        t.start();
                        runningThreads.add(t);

                    } else if (op == 2) { // login
                        String u = readNonEmpty(sc, "Username: ");
                        String p = readNonEmpty(sc, "Password: ");

                        try {
                            authed = api.login(u, p);
                            if (authed) {
                                currentUser = u;
                                isAdmin = "admin".equals(u);
                                System.out.println("[OK] Login efetuado.");
                                if (isAdmin) System.out.println("[MODO ADMIN]");
                            } else {
                                currentUser = null;
                                isAdmin = false;
                                System.out.println("[ERR] Login falhou.");
                            }
                        } catch (IOException | InterruptedException e) {
                            System.out.println("[ERR] Login: " + e.getMessage());
                            currentUser = null;
                            isAdmin = false;
                        }

                    } else {
                        System.out.println("Opção inválida");
                    }

                    continue;
                }
                
                if (op == 0) break;

                switch (op) {
                    case 1: { // addEvent
                        String product = readNonEmpty(sc, "Produto: ");
                        int qty = readInt(sc, "Quantidade: ");
                        double price = readDouble(sc, "Preço unitário: ");

                        Thread t = new Thread(() -> {
                            try {
                                boolean ok = api.addEvent(product, qty, price);
                                System.out.println(ok ? "[OK] Evento inserido" : "[ERR] addEvent falhou");
                            } catch (IOException | InterruptedException e) {
                                System.out.println("[ERR] addEvent: " + e.getMessage());
                                Thread.currentThread().interrupt();
                            }
                        });
                        t.start();
                        runningThreads.add(t);
                        break;
                    }

                    case 2: { // newDay
                        if (!isAdmin) {
                            System.out.println("[ERR] Operação apenas disponível para admin.");
                            break;
                        }

                        Thread t = new Thread(() -> {
                            try {
                                boolean ok = api.newDay();
                                System.out.println(ok ? "[OK] Novo dia iniciado" : "[ERR] newDay falhou");
                            } catch (IOException | InterruptedException e) {
                                System.out.println("[ERR] newDay: " + e.getMessage());
                                Thread.currentThread().interrupt();
                            }
                        });
                        t.start();
                        runningThreads.add(t);
                        break;
                    }

                    case 3: { // today events
                        Thread t = new Thread(() -> {
                            try {
                                List<String> events = api.getTodayEvents();
                                if (events == null) {
                                    System.out.println("[ERR] getTodayEvents falhou");
                                    return;
                                }
                                System.out.println("Eventos de hoje (" + events.size() + "):");
                                for (String s : events) System.out.println("  " + s);
                            } catch (IOException | InterruptedException e) {
                                System.out.println("[ERR] getTodayEvents: " + e.getMessage());
                                Thread.currentThread().interrupt();
                            }
                        });
                        t.start();
                        runningThreads.add(t);
                        break;
                    }

                    case 4: { // aggregation
                        System.out.println("Tipo de agregação:");
                        System.out.println("1) quantitySoldinTheLastDays");
                        System.out.println("2) volumeSoldinTheLastDays");
                        System.out.println("3) mediumValueSoldinTheLastDays");
                        System.out.println("4) maximumValueSoldinTheLastDays");

                        int type = readInt(sc, "Escolha: ");
                        String product = readNonEmpty(sc, "Produto: ");
                        int d = readInt(sc, "d (dias anteriores): ");

                        Thread t = new Thread(() -> {
                            try {
                                switch (type) {
                                    case 1: {
                                        int v = api.quantitySoldinTheLastDays(product, d);
                                        System.out.println("quantitySoldinTheLastDays(" + product + "," + d + ") = " + v);
                                        break;
                                    }
                                    case 2: {
                                        double v = api.volumeSoldinTheLastDays(product, d);
                                        System.out.println("volumeSoldinTheLastDays(" + product + "," + d + ") = " + v);
                                        break;
                                    }
                                    case 3: {
                                        double v = api.mediumValueSoldinTheLastDays(product, d);
                                        System.out.println("mediumValueSoldinTheLastDays(" + product + "," + d + ") = " + v);
                                        break;
                                    }
                                    case 4: {
                                        double v = api.maximumValueSoldinTheLastDays(product, d);
                                        System.out.println("maximumValueSoldinTheLastDays(" + product + "," + d + ") = " + v);
                                        break;
                                    }
                                    default:
                                        System.out.println("[ERR] Tipo inválido.");
                                }
                            } catch (IOException | InterruptedException e) {
                                System.out.println("[ERR] Aggregation: " + e.getMessage());
                                Thread.currentThread().interrupt();
                            }
                        });
                        t.start();
                        runningThreads.add(t);
                        break;
                    }

                    case 5: { // filter events
                        int d = readInt(sc, "d (dias anteriores): ");
                        List<String> products = readProductsList(sc);

                        Thread t = new Thread(() -> {
                            try {
                                List<String> events = api.getFilteredEvents(d, products);
                                if (events == null) {
                                    System.out.println("[ERR] getFilteredEvents falhou");
                                    return;
                                }
                                System.out.println("Eventos filtrados (" + events.size() + "):");
                                for (String s : events) System.out.println("  " + s);
                            } catch (IOException | InterruptedException e) {
                                System.out.println("[ERR] getFilteredEvents: " + e.getMessage());
                                Thread.currentThread().interrupt();
                            }
                        });
                        t.start();
                        runningThreads.add(t);
                        break;
                    }

                    case 6: { // wait simultaneous
                        String p1 = readNonEmpty(sc, "Produto p1: ");
                        String p2 = readNonEmpty(sc, "Produto p2: ");

                        Thread t = new Thread(() -> {
                            try {
                                boolean ok = api.waitSimultaneousSales(p1, p2);
                                System.out.println("waitSimultaneousSales(" + p1 + "," + p2 + ") -> " + ok);
                            } catch (IOException | InterruptedException e) {
                                System.out.println("[ERR] waitSimultaneousSales: " + e.getMessage());
                                Thread.currentThread().interrupt();
                            }
                        });
                        t.start();
                        runningThreads.add(t);
                        break;
                    }

                    case 7: { // wait consecutive
                        int n = readInt(sc, "n vendas consecutivas: ");

                        Thread t = new Thread(() -> {
                            try {
                                String prod = api.waitConsecutiveSales(n);
                                System.out.println("waitConsecutiveSales(" + n + ") -> " + prod);
                            } catch (IOException | InterruptedException e) {
                                System.out.println("[ERR] waitConsecutiveSales: " + e.getMessage());
                                Thread.currentThread().interrupt();
                            }
                        });
                        t.start();
                        runningThreads.add(t);
                        break;
                    }

                    case 8: { // logout
                        authed = false;
                        isAdmin = false;
                        currentUser = null;
                        System.out.println("[OK] Logout");
                        break;
                    }

                    default:
                        System.out.println("Opção inválida");
                }
            }

            System.out.println("\nA terminar... a aguardar threads lançadas");
            for (Thread t : runningThreads) {
                try { t.join(); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }

            api.close();
            System.out.println("Bye");

        } catch (IOException e) {
            System.out.println("[ERR] Falha ao iniciar cliente: " + e.getMessage());
        }
    }
}
