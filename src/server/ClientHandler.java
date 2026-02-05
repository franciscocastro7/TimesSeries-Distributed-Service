package server;

import java.io.*;
import java.net.Socket;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

import common.Protocol;

public class ClientHandler implements Runnable {
    private final Socket socket;
    private final AuthService auth;
    private final TimeSeriesService ts;
    private boolean authenticated = false;
    private String username;

    private final ReentrantLock writeLock = new ReentrantLock();

    public ClientHandler(Socket socket, AuthService auth, TimeSeriesService ts) {
        this.socket = socket;
        this.auth = auth;
        this.ts = ts;
    }

    @Override
    public void run() {
        try {
            DataInputStream in = new DataInputStream(socket.getInputStream());
            DataOutputStream out = new DataOutputStream(socket.getOutputStream());

            System.out.println("[Server] Cliente ligado");

            while (true) {
                int requestId = in.readInt();
                int operationCode = in.readInt();
                int len = in.readInt();

                if (len < 0) {
                    safeWriteResponse(out, requestId, Protocol.STATUS_ERR, new byte[0]);
                    break;
                }

                byte[] body = readFully(in, len);
                DataInputStream pin = new DataInputStream(new ByteArrayInputStream(body));

                switch (operationCode) {

                    case Protocol.OPERATION_REGISTER: {
                        System.out.println("[Server] reqId=" + requestId + " op=" + operationCode);

                        String usernameRegister = pin.readUTF();
                        String passwordRegister = pin.readUTF();

                        int status = auth.register(usernameRegister, passwordRegister)
                                ? Protocol.STATUS_OK
                                : Protocol.STATUS_ERR;

                        safeWriteResponse(out, requestId, status, new byte[0]);
                        break;
                    }

                    case Protocol.OPERATION_LOGIN: {
                        System.out.println("[Server] reqId=" + requestId + " op=" + operationCode);

                        String usernameLogin = pin.readUTF();
                        String passwordLogin = pin.readUTF();

                        if (auth.login(usernameLogin, passwordLogin)) {
                            authenticated = true;
                            this.username = usernameLogin;
                            safeWriteResponse(out, requestId, Protocol.STATUS_OK, new byte[0]);
                        } else {
                            safeWriteResponse(out, requestId, Protocol.STATUS_ERR, new byte[0]);
                        }
                        break;
                    }

                    case Protocol.OPERATION_ADD_EVENT: {
                        System.out.println("[Server] reqId=" + requestId + " op=" + operationCode);

                        String productAdd = pin.readUTF();
                        int quantityAdd = pin.readInt();
                        double unitPriceAdd = pin.readDouble();

                        if (!authenticated) {
                            safeWriteResponse(out, requestId, Protocol.STATUS_ERR, new byte[0]);
                            break;
                        }

                        ts.addEvent(productAdd, quantityAdd, unitPriceAdd, LocalTime.now());
                        safeWriteResponse(out, requestId, Protocol.STATUS_OK, new byte[0]);
                        break;
                    }

                    case Protocol.OPERATION_NEW_DAY: {
                        System.out.println("[Server] reqId=" + requestId + " op=" + operationCode);

                        if (!authenticated || !auth.isAdmin(username)) {
                            safeWriteResponse(out, requestId, Protocol.STATUS_ERR, new byte[0]);
                            break;
                        }

                        ts.newDay();
                        safeWriteResponse(out, requestId, Protocol.STATUS_OK, new byte[0]);
                        break;
                    }

                    case Protocol.OPERATION_GET_TODAY_EVENTS: {
                        System.out.println("[Server] reqId=" + requestId + " op=" + operationCode);

                        if (!authenticated) {
                            safeWriteResponse(out, requestId, Protocol.STATUS_ERR, new byte[0]);
                            break;
                        }

                        List<Event> events = ts.getDayEvents(ts.getCurrentDay());
                        if (events == null) {
                            safeWriteResponse(out, requestId, Protocol.STATUS_ERR, new byte[0]);
                            break;
                        }

                        ByteArrayOutputStream bout = new ByteArrayOutputStream();
                        DataOutputStream pout = new DataOutputStream(bout);

                        pout.writeInt(events.size());
                        for (Event e : events) {
                            pout.writeUTF(e.getProduct());
                            pout.writeInt(e.getQuantity());
                            pout.writeDouble(e.getUnitPrice());
                            pout.writeUTF(e.getTime().toString());
                        }
                        pout.flush();

                        safeWriteResponse(out, requestId, Protocol.STATUS_OK, bout.toByteArray());
                        break;
                    }

                    case Protocol.OPERATION_GET_LAST_DAYS_QUANTITY_SELLS: {
                        System.out.println("[Server] reqId=" + requestId + " op=" + operationCode);

                        String productQuantity = pin.readUTF();
                        int daysQuantity = pin.readInt();

                        if (!authenticated) {
                            safeWriteResponse(out, requestId, Protocol.STATUS_ERR, new byte[0]);
                            break;
                        }

                        int totalSold = ts.quantitySoldinTheLastDays(productQuantity, daysQuantity);
                        if (totalSold < 0) {
                            safeWriteResponse(out, requestId, Protocol.STATUS_ERR, new byte[0]);
                            break;
                        }

                        ByteArrayOutputStream bout = new ByteArrayOutputStream();
                        DataOutputStream pout = new DataOutputStream(bout);
                        pout.writeInt(totalSold);
                        pout.flush();

                        safeWriteResponse(out, requestId, Protocol.STATUS_OK, bout.toByteArray());
                        break;
                    }

                    case Protocol.OPERATION_GET_LAST_DAYS_VALUE_SELLS: {
                        System.out.println("[Server] reqId=" + requestId + " op=" + operationCode);

                        String productValue = pin.readUTF();
                        int daysValue = pin.readInt();

                        if (!authenticated) {
                            safeWriteResponse(out, requestId, Protocol.STATUS_ERR, new byte[0]);
                            break;
                        }

                        double valueSold = ts.volumeSoldinTheLastDays(productValue, daysValue);
                        if (valueSold < 0) {
                            safeWriteResponse(out, requestId, Protocol.STATUS_ERR, new byte[0]);
                            break;
                        }

                        ByteArrayOutputStream bout = new ByteArrayOutputStream();
                        DataOutputStream pout = new DataOutputStream(bout);
                        pout.writeDouble(valueSold);
                        pout.flush();

                        safeWriteResponse(out, requestId, Protocol.STATUS_OK, bout.toByteArray());
                        break;
                    }

                    case Protocol.OPERATION_GET_LAST_DAYS_AVERAGE: {
                        System.out.println("[Server] reqId=" + requestId + " op=" + operationCode);

                        String productAverage = pin.readUTF();
                        int daysAverage = pin.readInt();

                        if (!authenticated) {
                            safeWriteResponse(out, requestId, Protocol.STATUS_ERR, new byte[0]);
                            break;
                        }

                        double avg = ts.mediumValueSoldinTheLastDays(productAverage, daysAverage);
                        if (avg < 0) {
                            safeWriteResponse(out, requestId, Protocol.STATUS_ERR, new byte[0]);
                            break;
                        }

                        ByteArrayOutputStream bout = new ByteArrayOutputStream();
                        DataOutputStream pout = new DataOutputStream(bout);
                        pout.writeDouble(avg);
                        pout.flush();

                        safeWriteResponse(out, requestId, Protocol.STATUS_OK, bout.toByteArray());
                        break;
                    }

                    case Protocol.OPERATION_GET_MAXIMUM_LAST_DAYS: {
                        System.out.println("[Server] reqId=" + requestId + " op=" + operationCode);

                        String productMax = pin.readUTF();
                        int daysMax = pin.readInt();

                        if (!authenticated) {
                            safeWriteResponse(out, requestId, Protocol.STATUS_ERR, new byte[0]);
                            break;
                        }

                        double max = ts.maximumValueSoldinTheLastDays(productMax, daysMax);
                        if (max < 0) {
                            safeWriteResponse(out, requestId, Protocol.STATUS_ERR, new byte[0]);
                            break;
                        }

                        ByteArrayOutputStream bout = new ByteArrayOutputStream();
                        DataOutputStream pout = new DataOutputStream(bout);
                        pout.writeDouble(max);
                        pout.flush();

                        safeWriteResponse(out, requestId, Protocol.STATUS_OK, bout.toByteArray());
                        break;
                    }

                    case Protocol.OPERATION_GET_FILTERED_EVENTS: {
                        System.out.println("[Server] reqId=" + requestId + " op=" + operationCode);

                        int d = pin.readInt();
                        int n = pin.readInt();

                        ArrayList<String> products = new ArrayList<>();
                        for (int i = 0; i < n; i++) products.add(pin.readUTF());

                        if (!authenticated) {
                            safeWriteResponse(out, requestId, Protocol.STATUS_ERR, new byte[0]);
                            break;
                        }

                        Map<String, List<Event>> grouped = ts.getFilteredEventsGrouped(d, products);
                        if (grouped == null) {
                            safeWriteResponse(out, requestId, Protocol.STATUS_ERR, new byte[0]);
                            break;
                        }

                        ByteArrayOutputStream bout = new ByteArrayOutputStream();
                        DataOutputStream pout = new DataOutputStream(bout);

                        pout.writeInt(grouped.size());
                        for (Map.Entry<String, List<Event>> entry : grouped.entrySet()) {
                            String product = entry.getKey();
                            List<Event> events = entry.getValue();

                            pout.writeUTF(product);
                            pout.writeInt(events.size());

                            for (Event e : events) {
                                pout.writeInt(e.getQuantity());
                                pout.writeDouble(e.getUnitPrice());
                                pout.writeInt(e.getTime().toSecondOfDay());
                            }
                        }

                        pout.flush();
                        safeWriteResponse(out, requestId, Protocol.STATUS_OK, bout.toByteArray());
                        break;
                    }

                    case Protocol.OPERATION_WAIT_SIMULTANEOUS: {
                        System.out.println("[Server] reqId=" + requestId + " op=" + operationCode);

                        // ler argumentos já aqui (no thread principal)
                        String p1 = pin.readUTF();
                        String p2 = pin.readUTF();

                        if (!authenticated) {
                            safeWriteResponse(out, requestId, Protocol.STATUS_ERR, new byte[0]);
                            break;
                        }

                        final int reqId = requestId;
                        new Thread(() -> {
                            try {
                                boolean result = ts.waitSimultaneousSales(p1, p2);

                                ByteArrayOutputStream bout = new ByteArrayOutputStream();
                                DataOutputStream pout = new DataOutputStream(bout);
                                pout.writeBoolean(result);
                                pout.flush();

                                safeWriteResponse(out, reqId, Protocol.STATUS_OK, bout.toByteArray());
                            } catch (InterruptedException e) {
                                try {
                                    safeWriteResponse(out, reqId, Protocol.STATUS_ERR, new byte[0]);
                                } catch (IOException ignored) { }
                            } catch (IOException ignored) {
                                // cliente pode ter desligado ...
                            }
                        }).start();

                        // não bloqueia aqui
                        break;
                    }

                    case Protocol.OPERATION_WAIT_CONSECUTIVE: {
                        System.out.println("[Server] reqId=" + requestId + " op=" + operationCode);

                        int n = pin.readInt();

                        if (!authenticated) {
                            safeWriteResponse(out, requestId, Protocol.STATUS_ERR, new byte[0]);
                            break;
                        }

                        final int reqId = requestId;
                        new Thread(() -> {
                            try {
                                String product = ts.waitConsecutiveSales(n);

                                ByteArrayOutputStream bout = new ByteArrayOutputStream();
                                DataOutputStream pout = new DataOutputStream(bout);

                                if (product == null) {
                                    pout.writeBoolean(false);
                                } else {
                                    pout.writeBoolean(true);
                                    pout.writeUTF(product);
                                }
                                pout.flush();

                                safeWriteResponse(out, reqId, Protocol.STATUS_OK, bout.toByteArray());
                            } catch (InterruptedException e) {
                                try {
                                    safeWriteResponse(out, reqId, Protocol.STATUS_ERR, new byte[0]);
                                } catch (IOException ignored) { }
                            } catch (IOException ignored) {
                            }
                        }).start();

                        break;
                    }
                    default: {
                        safeWriteResponse(out, requestId, Protocol.STATUS_ERR, new byte[0]);
                        socket.close();
                        return;
                    }
                }
            }

        } catch (EOFException e) {
            System.out.println("[Server] Cliente desligado");
        } catch (IOException e) {
            e.printStackTrace();
        } finally {
            try {
                socket.close();
            } catch (IOException ignored) { }
        }
    }

    private static byte[] readFully(DataInputStream in, int len) throws IOException {
        if (len == 0) return new byte[0];
        byte[] b = new byte[len];
        in.readFully(b);
        return b;
    }

    private void safeWriteResponse(DataOutputStream out, int requestId, int status, byte[] payload) throws IOException {
        writeLock.lock();
        try {
            writeResponse(out, requestId, status, payload);
        } finally {
            writeLock.unlock();
        }
    }

    private static void writeResponse(DataOutputStream out, int requestId, int status, byte[] payload) throws IOException {
        if (payload == null) payload = new byte[0];
        out.writeInt(requestId);
        out.writeInt(status);
        out.writeInt(payload.length);
        if (payload.length > 0) out.write(payload);
        out.flush();
    }
}
