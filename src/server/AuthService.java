package server;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

public class AuthService {
    private static final String ADMIN_USER = "admin";
    private static final String ADMIN_PASS = "admin";
    private Map<String, String> users = new HashMap<>();
    private final ReentrantLock lock = new ReentrantLock();

    public AuthService() {
        users.put(ADMIN_USER, ADMIN_PASS);
    }

    boolean register(String user, String pass) {
        lock.lock();
        try {
            if (users.containsKey(user)) return false;
            else {
                users.put(user, pass);
                return true;
            }
        } finally {
            lock.unlock();
        }

    }

    boolean login(String user, String pass) {
        lock.lock();
        try {
            String stored = users.get(user);
            if (stored == null) return false;
            else {
                if (stored.equals(pass))
                    return true;
                else
                    return false;
            }
        } finally {
            lock.unlock();
        }

    }

    boolean isAdmin(String user) {
        return ADMIN_USER.equals(user);
    }
}
