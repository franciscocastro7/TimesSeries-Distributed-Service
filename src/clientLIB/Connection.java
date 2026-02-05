package clientLIB;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.Socket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

public class Connection {
    Socket socket;
    DataInputStream in;
    DataOutputStream out;

    private int nextReqId = 1;

    private final Map<Integer, Pending> pendings = new HashMap<>();

    private final ReentrantLock lock = new ReentrantLock();
    private final ReentrantLock writeLock = new ReentrantLock();
    private final ReentrantLock pendingLock = new ReentrantLock();
    private final ReentrantLock stateLock = new ReentrantLock();

    private Thread reader;
    private boolean closed = false;

    public Connection(String host, int port) throws IOException {
        this.socket = new Socket(host, port);
        this.in = new DataInputStream(socket.getInputStream());
        this.out = new DataOutputStream(socket.getOutputStream());
        startReader();
    }

    public class Pending {
        int status;
        byte[] payload;
        boolean done = false;

        ReentrantLock lock = new ReentrantLock();
        Condition ready = lock.newCondition();

    }

    public class Response {
        public int status;
        public byte[] payload;

        public Response(int status, byte[] payload) {
            this.status = status;
            this.payload = payload;
        }
    }

    public int getNextReqId() {
        lock.lock();
        try {
            return nextReqId++;
        } finally {
            lock.unlock();
        }
    }

    private void startReader() {
        reader = new Thread(new Runnable() {
            @Override
            public void run() {
                readerLoop();
            }
        });
        reader.start();
    }

    private void readerLoop() {
        try {
            while (true) {
                int readId = in.readInt();
                int status = in.readInt();
                int len = in.readInt();

                if (len < 0)
                    throw new IOException("Invalid payload length");

                byte[] body = readFully(len);

                Pending p;
                pendingLock.lock();
                try {
                    p = pendings.remove(readId);
                } finally {
                    pendingLock.unlock();
                }

                if (p != null) {
                    p.lock.lock();
                    try {
                        p.status = status;
                        p.payload = body;
                        p.done = true;
                        p.ready.signal();
                    } finally {
                        p.lock.unlock();
                    }
                }
            }
        } catch (EOFException e) {
            closeAndWakeAll();
        } catch (IOException e) {
            closeAndWakeAll();
        }
    }

    private byte[] readFully(int len) throws IOException {
        if (len == 0)
            return new byte[0];
        byte[] b = new byte[len];
        in.readFully(b);
        return b;
    }

    private void closeAndWakeAll() {
        stateLock.lock();
        try {
            if (closed)
                return;
            closed = true;
        } finally {
            stateLock.unlock();
        }

        ArrayList<Pending> toWake = new ArrayList<>();
        pendingLock.lock();
        try {
            toWake.addAll(pendings.values());
            pendings.clear();
        } finally {
            pendingLock.unlock();
        }

        for (Pending p : toWake) {
            p.lock.lock();
            try {
                p.status = -1;
                p.payload = new byte[0];
                p.done = true;
                p.ready.signal();
            } finally {
                p.lock.unlock();
            }
        }
    }

    public Response request(int opcode, byte[] payload) throws IOException, InterruptedException {
        if (payload == null)
            payload = new byte[0];

        stateLock.lock();
        try {
            if (closed)
                throw new IOException("Connection closed");
        } finally {
            stateLock.unlock();
        }

        int rid = getNextReqId();
        Pending p = new Pending();

        pendingLock.lock();
        try {
            pendings.put(rid, p);
        } finally {
            pendingLock.unlock();
        }

        writeLock.lock();
        try {
            out.writeInt(rid);
            out.writeInt(opcode);
            out.writeInt(payload.length);
            if (payload.length > 0)
                out.write(payload);
            out.flush();
        } finally {
            writeLock.unlock();
        }

        p.lock.lock();
        try {
            while (!p.done) {
                p.ready.await();
            }
            return new Response(p.status, p.payload);
        } finally {
            p.lock.unlock();
        }
    }

    public void close() throws IOException {
        closeAndWakeAll();
        try {
            in.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
        try {
            out.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
        try {
            socket.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

}
