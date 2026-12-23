package shared;

import java.io.Serializable;
import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

/**
 * Interface đồng bộ dữ liệu 2 chiều qua Java RMI giữa Server 1 (1099) và Server 2 (1100).
 */
public interface DataSyncService extends Remote {
    String SERVICE_NAME = "BusDataSyncService";

    void syncAdd(String entityType, Serializable data, String originNodeId) throws RemoteException;

    void syncBatchAdd(String entityType, List<? extends Serializable> items, String originNodeId) throws RemoteException;

    void syncUpdate(String entityType, Serializable data, String originNodeId) throws RemoteException;

    void syncDelete(String entityType, Serializable id, String originNodeId) throws RemoteException;

    void syncBatchDelete(String entityType, List<? extends Serializable> ids, String originNodeId) throws RemoteException;

    void syncClearAll(String entityType, String originNodeId) throws RemoteException;

    SyncSnapshot getFullData() throws RemoteException;
}
