package common;

public class Protocol {
    public static final int OPERATION_REGISTER = 1;
    public static final int OPERATION_LOGIN = 2;
    public static final int OPERATION_ADD_EVENT = 3;
    public static final int OPERATION_NEW_DAY = 4;
    public static final int OPERATION_GET_TODAY_EVENTS = 5;
    public static final int OPERATION_GET_LAST_DAYS_QUANTITY_SELLS = 6;
    public static final int OPERATION_GET_LAST_DAYS_VALUE_SELLS = 7;
    public static final int OPERATION_GET_LAST_DAYS_AVERAGE = 8;
    public static final int OPERATION_GET_MAXIMUM_LAST_DAYS = 9;
    public static final int OPERATION_GET_FILTERED_EVENTS = 10;

    public static final int STATUS_OK = 0;
    public static final int STATUS_ERR = 1;

    public static final int OPERATION_WAIT_SIMULTANEOUS = 100;
    public static final int OPERATION_WAIT_CONSECUTIVE  = 101;
}
