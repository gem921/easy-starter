package cn.smart.monitorx.internal;

public interface MonitorXTrace {

    Call start(String name);

    interface Call extends AutoCloseable {

        void markError();

        @Override
        void close();
    }
}
