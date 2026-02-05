package server;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.locks.Condition;
import java.io.File;
import java.io.FileInputStream;

public class TimeSeriesService {
    private LocalDate currentDay;
    private List<Event> currentDayEvents;
    private Map<LocalDate, List<Event>> history;
    private int maxDays; // D
    private Map<LocalDate, Map<String, DailyProductStats>> cache;
    private int maxMemDays; // S
    private List<LocalDate> daysInMemory;
    private final String dataDir = "data";
    private List<LocalDate> allDays; // todos os dias guardados (no total, até D)

    public TimeSeriesService(int maxDays, int maxMemDays) {
        this.currentDay = LocalDate.now();
        this.currentDayEvents = new ArrayList<>();
        this.history = new HashMap<>();
        this.maxDays = maxDays;
        this.cache = new HashMap<>();

        this.maxMemDays = maxMemDays;
        this.daysInMemory = new ArrayList<>();
        this.allDays = new ArrayList<>();

        new File(dataDir).mkdirs();
    }

    private final ReentrantLock lock = new ReentrantLock();

    private final ReentrantLock notifLock = new ReentrantLock();
    private final Condition notifChanged = notifLock.newCondition();

    private int dayVersion = 0;

    // produtos vendidos hoje
    private final Map<String, Integer> soldToday = new HashMap<>();

    // sequência de vendas consecutivas
    private String lastProduct = null;
    private int streak = 0;

    public LocalDate getCurrentDay() {
        lock.lock();
        try {
            return currentDay;
        } finally {
            lock.unlock();
        }
    }

    public void addEvent(String product, int quantity, double unitPrice, LocalTime time) { // Mais tarde preocupar com
                                                                                           // concorrencia
        lock.lock();
        try {
            Event e = new Event(product, quantity, unitPrice, time);
            currentDayEvents.add(e);
            signalSale(product);
        } finally {
            lock.unlock();
        }
    }

    public void newDay() {
        lock.lock();
        try {
            // 1 persistir o dia que terminou
            persistDay(currentDay, currentDayEvents);

            // 2 registar este dia no total (para limitar a D)
            allDays.add(currentDay);

            // 3 se ultrapassar D dias no total, apagar o mais antigo
            if (allDays.size() > maxDays) {
                LocalDate oldest = allDays.remove(0);

                // remover da memória se ainda lá estiver
                history.remove(oldest);
                cache.remove(oldest);
                daysInMemory.remove(oldest);

                // apagar ficheiro do disco
                String filename = dataDir + "/day-" + oldest.toString() + ".bin";
                new File(filename).delete();
            }

            // 4 guardar em memória (limite S)
            history.put(currentDay, currentDayEvents);
            daysInMemory.add(currentDay);

            if (daysInMemory.size() > maxMemDays) {
                LocalDate toRemove = daysInMemory.remove(0);
                history.remove(toRemove);
                cache.remove(toRemove);
            }

            // 5) avançar para novo dia
            currentDay = currentDay.plusDays(1);
            currentDayEvents = new ArrayList<>();

            signalNewDay();

        } finally {
            lock.unlock();
        }
    }

    public List<Event> getDayEvents(LocalDate date) {
        lock.lock();
        try {
            if (date.equals(currentDay)) {
                return new ArrayList<>(currentDayEvents);
            }
            List<Event> events = history.get(date);
            if (events == null)
                return null;
            return new ArrayList<>(events);
        } finally {
            lock.unlock();
        }
    }

    public int quantitySoldinTheLastDays(String product, int days) {
        lock.lock();
        try {
            if (days < 1 || days > maxDays)
                return -1;

            int total = 0;

            for (int k = 1; k <= days; k++) {
                LocalDate data = currentDay.minusDays(k);
                DailyProductStats stats = getStatsForDayAndProduct(data, product);

                total += stats.getTotalQuantity();

            }
            return total;
        } finally {
            lock.unlock();
        }
    }

    public double volumeSoldinTheLastDays(String product, int days) {
        lock.lock();
        try {
            if (days < 1 || days > maxDays)
                return -1;

            double valor = 0;

            for (int k = 1; k <= days; k++) {
                LocalDate data = currentDay.minusDays(k);
                DailyProductStats stats = getStatsForDayAndProduct(data, product);

                valor += stats.getTotalValue();
            }

            return valor;
        } finally {
            lock.unlock();
        }
    }

    public double mediumValueSoldinTheLastDays(String product, int days) {
        lock.lock();
        try {
            if (days < 1 || days > maxDays)
                return -1;

            int contador = 0;
            double valortotal = 0;
            double media;

            for (int k = 1; k <= days; k++) {
                LocalDate data = currentDay.minusDays(k);
                DailyProductStats stats = getStatsForDayAndProduct(data, product);

                valortotal += stats.getTotalValue();
                contador += stats.getTotalQuantity();
            }

            if (contador != 0)
                media = valortotal / contador;
            else
                return 0;

            return media;
        } finally {
            lock.unlock();
        }
    }

    public double maximumValueSoldinTheLastDays(String product, int days) {
        lock.lock();
        try {
            if (days < 1 || days > maxDays)
                return -1;

            double max = 0;

            for (int k = 1; k <= days; k++) {
                LocalDate data = currentDay.minusDays(k);
                DailyProductStats stats = getStatsForDayAndProduct(data, product);

                if (max < stats.getMaxUnitPrice())
                    max = stats.getMaxUnitPrice();
            }

            return max;
        } finally {
            lock.unlock();
        }
    }

    private DailyProductStats getStatsForDayAndProduct(LocalDate date, String product) {
        // Nota: é private e é chamado dentro de metodos que já fazem lock.

        // 1 Cache (mesmo que o dia nao esteja em memoria)
        Map<String, DailyProductStats> productsForDay = cache.get(date);
        if (productsForDay != null) {
            DailyProductStats cached = productsForDay.get(product);
            if (cached != null) return cached;
        }

        // garantir mapa do dia na cache
        if (productsForDay == null) {
            productsForDay = new HashMap<>();
            cache.put(date, productsForDay);
        }

        // 2 Dia nao esta em memoria -> calcula do disco e mete na cache
        if (!history.containsKey(date)) {
            DailyProductStats stats = computeStatsFromDisk(date, product);
            productsForDay.put(product, stats);
            return stats;
        }

        // 3 Dia esta em memoria -> calcula a partir de history e guarda na cache
        List<Event> events = history.get(date);
        if (events == null) {
            DailyProductStats zeros = new DailyProductStats(0, 0, 0);
            productsForDay.put(product, zeros);
            return zeros;
        }

        int totalQuantity = 0;
        double totalValue = 0;
        double maxUnitPrice = 0;

        for (Event e : events) {
            if (e.getProduct().equals(product)) {
                totalQuantity += e.getQuantity();
                totalValue += e.getTotalPrice();
                if (e.getUnitPrice() > maxUnitPrice) maxUnitPrice = e.getUnitPrice();
            }
        }

        DailyProductStats stats = new DailyProductStats(totalQuantity, totalValue, maxUnitPrice);
        productsForDay.put(product, stats);
        return stats;
    }


    public List<Event> getFilteredEventsLastDay(int d, List<String> products) {
        lock.lock();
        try {
            if (d < 1 || d > maxDays)
                return null;

            LocalDate date = currentDay.minusDays(d);

            // se está em memória, filtra em memória
            if (history.containsKey(date)) {
                List<Event> events = history.get(date);
                if (events == null)
                    return new ArrayList<>();

                List<Event> res = new ArrayList<>();
                for (Event e : events) {
                    for (String p : products) {
                        if (e.getProduct().equals(p)) {
                            res.add(e);
                            break;
                        }
                    }
                }
                return res;
            }

            // se não está em memória, filtra do disco
            return filterEventsFromDisk(date, products);

        } finally {
            lock.unlock();
        }
    }

    public Map<String, List<Event>> getFilteredEventsGrouped(int dayOffset, List<String> products) {
        List<Event> filtered = getFilteredEventsLastDay(dayOffset, products);
        if (filtered == null)
            return null;

        Map<String, List<Event>> grouped = new TreeMap<>();
        for (Event e : filtered) {
            grouped.computeIfAbsent(e.getProduct(), k -> new ArrayList<>()).add(e);
        }

        for (List<Event> list : grouped.values()) {
            list.sort(Comparator.comparing(Event::getTime));
        }

        return grouped;
    }

    private List<Event> filterEventsFromDisk(LocalDate date, List<String> products) {
        List<Event> res = new ArrayList<>();

        String filename = dataDir + "/day-" + date.toString() + ".bin";
        File f = new File(filename);
        if (!f.exists())
            return res;

        try {
            DataInputStream in = new DataInputStream(new FileInputStream(f));

            int n = in.readInt();
            for (int i = 0; i < n; i++) {
                String p = in.readUTF();
                int q = in.readInt();
                double price = in.readDouble();
                LocalTime t = LocalTime.parse(in.readUTF());

                // verificar se p está na lista products
                for (String wanted : products) {
                    if (p.equals(wanted)) {
                        res.add(new Event(p, q, price, t));
                        break;
                    }
                }
            }

            in.close();
        } catch (IOException e) {
            e.printStackTrace();
        }

        return res;
    }

    public boolean waitSimultaneousSales(String p1, String p2) throws InterruptedException {
        notifLock.lock();
        try {
            int myDay = dayVersion;

            while (dayVersion == myDay) {
                boolean has1 = soldToday.containsKey(p1);
                boolean has2 = soldToday.containsKey(p2);

                if (has1 && has2)
                    return true;

                notifChanged.await();
            }

            // dia mudou
            return false;
        } finally {
            notifLock.unlock();
        }
    }

    public String waitConsecutiveSales(int n) throws InterruptedException {
        notifLock.lock();
        try {
            int myDay = dayVersion;

            while (dayVersion == myDay) {
                if (streak >= n && lastProduct != null)
                    return lastProduct;
                notifChanged.await();
            }

            return null;
        } finally {
            notifLock.unlock();
        }
    }

    private void signalSale(String product) {
        notifLock.lock();
        try {
            soldToday.put(product, soldToday.getOrDefault(product, 0) + 1);

            if (product.equals(lastProduct)) {
                streak++;
            } else {
                lastProduct = product;
                streak = 1;
            }

            notifChanged.signalAll();
        } finally {
            notifLock.unlock();
        }
    }

    private void signalNewDay() {
        notifLock.lock();
        try {
            dayVersion++;
            soldToday.clear();
            lastProduct = null;
            streak = 0;
            notifChanged.signalAll();
        } finally {
            notifLock.unlock();
        }
    }

    private DailyProductStats computeStatsFromDisk(LocalDate date, String product) {
        String filename = dataDir + "/day-" + date.toString() + ".bin";
        java.io.File f = new java.io.File(filename);
        if (!f.exists())
            return new DailyProductStats(0, 0, 0);

        int totalQ = 0;
        double totalV = 0;
        double maxP = 0;

        try {
            DataInputStream in = new DataInputStream(
                    new java.io.FileInputStream(f));

            int n = in.readInt();
            for (int i = 0; i < n; i++) {
                String p = in.readUTF();
                int q = in.readInt();
                double price = in.readDouble();
                in.readUTF(); // time (não interessa aqui)

                if (p.equals(product)) {
                    totalQ += q;
                    totalV += q * price;
                    if (price > maxP)
                        maxP = price;
                }
            }
            in.close();
        } catch (IOException e) {
            e.printStackTrace();
        }

        return new DailyProductStats(totalQ, totalV, maxP);
    }

    private void persistDay(LocalDate date, List<Event> events) {
        try {
            String filename = dataDir + "/day-" + date.toString() + ".bin";
            DataOutputStream out = new DataOutputStream(
                    new java.io.FileOutputStream(filename));

            out.writeInt(events.size());
            for (Event e : events) {
                out.writeUTF(e.getProduct());
                out.writeInt(e.getQuantity());
                out.writeDouble(e.getUnitPrice());
                out.writeUTF(e.getTime().toString());
            }
            out.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

}
