package clientLIB;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import common.Protocol;

public class ClientAPI {
    private final Connection connection;

    public ClientAPI(String host, int port) throws IOException {
        this.connection = new Connection(host, port);
    }

    public boolean register(String user, String pass) throws IOException, InterruptedException {
        byte[] payload = buildUserPassPayload(user, pass);

        Connection.Response r = connection.request(Protocol.OPERATION_REGISTER, payload);

        return r.status == Protocol.STATUS_OK;
    }

    public boolean login(String user, String pass) throws IOException, InterruptedException {
        byte[] payload = buildUserPassPayload(user, pass);

        Connection.Response r = connection.request(Protocol.OPERATION_LOGIN, payload);

        return r.status == Protocol.STATUS_OK;
    }

    public boolean addEvent(String product, int quantity, double unitPrice) throws IOException, InterruptedException {
        ByteArrayOutputStream bout = new ByteArrayOutputStream();
        DataOutputStream dout = new DataOutputStream(bout);

        dout.writeUTF(product);
        dout.writeInt(quantity);
        dout.writeDouble(unitPrice);
        dout.flush();

        Connection.Response r = connection.request(Protocol.OPERATION_ADD_EVENT, bout.toByteArray());

        return r.status == Protocol.STATUS_OK;
    }

    public boolean newDay() throws IOException, InterruptedException {
        Connection.Response r = connection.request(Protocol.OPERATION_NEW_DAY, new byte[0]);

        return r.status == Protocol.STATUS_OK;
    }

    public List<String> getTodayEvents() throws IOException, InterruptedException {
        Connection.Response r = connection.request(Protocol.OPERATION_GET_TODAY_EVENTS, new byte[0]);

        if (r.status != Protocol.STATUS_OK) return null;

        DataInputStream din = new DataInputStream(new ByteArrayInputStream(r.payload));
        int n = din.readInt();

        List<String> result = new ArrayList<>();

        for (int i = 0; i < n; i++) {
            String product = din.readUTF();
            int quantity = din.readInt();
            double price = din.readDouble();
            String time = din.readUTF();
            result.add(product + " x" + quantity + " " + price + "$" + " [" + time + "]");
        }

        return result;
    }

    public int quantitySoldinTheLastDays(String product, int days) throws IOException, InterruptedException {
        byte[] payload = buildProductDaysPayload(product, days);

        Connection.Response r = connection.request(Protocol.OPERATION_GET_LAST_DAYS_QUANTITY_SELLS, payload);

        if (r.status != Protocol.STATUS_OK) return -1;

        DataInputStream din = new DataInputStream(new ByteArrayInputStream(r.payload));

        return din.readInt();
    }

    public double volumeSoldinTheLastDays(String product, int days) throws IOException, InterruptedException {
        byte[] payload = buildProductDaysPayload(product, days);

        Connection.Response r = connection.request(Protocol.OPERATION_GET_LAST_DAYS_VALUE_SELLS, payload);

        if (r.status != Protocol.STATUS_OK) return -1;

        DataInputStream din = new DataInputStream(new ByteArrayInputStream(r.payload));
        return din.readDouble();
    }

    public double mediumValueSoldinTheLastDays(String product, int days) throws IOException, InterruptedException {
        byte[] payload = buildProductDaysPayload(product, days);

        Connection.Response r = connection.request(Protocol.OPERATION_GET_LAST_DAYS_AVERAGE, payload);

        if (r.status != Protocol.STATUS_OK) return -1;

        DataInputStream din = new DataInputStream(new ByteArrayInputStream(r.payload));
        return din.readDouble();
    }

    public double maximumValueSoldinTheLastDays(String product, int days) throws IOException, InterruptedException {
        byte[] payload = buildProductDaysPayload(product, days);

        Connection.Response r = connection.request(Protocol.OPERATION_GET_MAXIMUM_LAST_DAYS, payload);

        if (r.status != Protocol.STATUS_OK) return -1;

        DataInputStream din = new DataInputStream(new ByteArrayInputStream(r.payload));
        return din.readDouble();
    }


    private byte[] buildUserPassPayload(String user, String pass) throws IOException { // register e login
        ByteArrayOutputStream bout = new ByteArrayOutputStream();
        DataOutputStream dout = new DataOutputStream(bout);
        dout.writeUTF(user);
        dout.writeUTF(pass);
        dout.flush();
        return bout.toByteArray();
    }

    private byte[] buildProductDaysPayload(String product, int days) throws IOException {
        ByteArrayOutputStream bout = new ByteArrayOutputStream();
        DataOutputStream dout = new DataOutputStream(bout);
        dout.writeUTF(product);
        dout.writeInt(days);
        dout.flush();
        return bout.toByteArray();
    }

    public List<String> getFilteredEvents(int d, List<String> products)
            throws IOException, InterruptedException {

        if (products == null) products = new ArrayList<>();

        ByteArrayOutputStream bout = new ByteArrayOutputStream();
        DataOutputStream dout = new DataOutputStream(bout);

        dout.writeInt(d);
        dout.writeInt(products.size());
        for (String p : products) dout.writeUTF(p);
        dout.flush();

        Connection.Response r = connection.request(Protocol.OPERATION_GET_FILTERED_EVENTS, bout.toByteArray());
        if (r.status != Protocol.STATUS_OK) return null;

        DataInputStream din = new DataInputStream(new ByteArrayInputStream(r.payload));

        int numProducts = din.readInt();

        List<String> res = new ArrayList<>();

        for (int i = 0; i < numProducts; i++) {
            String product = din.readUTF();
            int numEvents = din.readInt();

            for (int j = 0; j < numEvents; j++) {
                int quantity = din.readInt();
                double price = din.readDouble();
                int secOfDay = din.readInt();

                java.time.LocalTime time = java.time.LocalTime.ofSecondOfDay(secOfDay);

                res.add(product + " x" + quantity + " " + price + "$" + " [" + time + "]");
            }
        }

        return res;
    }


    public boolean waitSimultaneousSales(String p1, String p2) throws IOException, InterruptedException {
        ByteArrayOutputStream bout = new ByteArrayOutputStream();
        DataOutputStream dout = new DataOutputStream(bout);
        dout.writeUTF(p1);
        dout.writeUTF(p2);
        dout.flush();

        Connection.Response r = connection.request(Protocol.OPERATION_WAIT_SIMULTANEOUS, bout.toByteArray());
        if (r.status != Protocol.STATUS_OK) return false;

        DataInputStream din = new DataInputStream(new ByteArrayInputStream(r.payload));
        return din.readBoolean();
    }

    public String waitConsecutiveSales(int n) throws IOException, InterruptedException {
        ByteArrayOutputStream bout = new ByteArrayOutputStream();
        DataOutputStream dout = new DataOutputStream(bout);
        dout.writeInt(n);
        dout.flush();

        Connection.Response r = connection.request(Protocol.OPERATION_WAIT_CONSECUTIVE, bout.toByteArray());
        if (r.status != Protocol.STATUS_OK) return null;

        DataInputStream din = new DataInputStream(new ByteArrayInputStream(r.payload));
        boolean found = din.readBoolean();
        if (!found) return null;
        return din.readUTF();
    }

    public void close() throws IOException {
        connection.close();
    }
}
