import { useCallback, useEffect, useState, useRef } from "react";
import api from "../../api";
import toastr from "../../Services/toastrService";

const STATUS_PRIORITY = {
    DELIVERED: 1,
    READY: 2,
    IN_PREPARATION: 3,
    PENDING: 4
};

function AdminViewOrders() {
    const [orders, setOrders] = useState([]);
    const [paymentStatusMap, setPaymentStatusMap] = useState({});
    const [selectedOrder, setSelectedOrder] = useState(null);
    const [filterTab, setFilterTab] = useState("ACTIVE");
    const [searchText, setSearchText] = useState("");

    const intervalRef = useRef(null);

    const sortOrders = useCallback(
        (list) =>
            [...list].sort(
                (a, b) =>
                    (STATUS_PRIORITY[a.status] || 99) -
                    (STATUS_PRIORITY[b.status] || 99)
            ),
        []
    );

    const loadData = useCallback(async () => {
        try {
            const [ordersRes, statusRes] = await Promise.all([
                api.get("/orders/kitchen"),
                api.get("/api/billing/status-map")
            ]);
            setOrders(sortOrders(ordersRes.data));
            setPaymentStatusMap(statusRes.data);
        } catch (err) {
            console.error("Failed to load admin orders:", err);
        }
    }, [sortOrders]);

    useEffect(() => {
        loadData();
        intervalRef.current = setInterval(loadData, 5000);
        return () => clearInterval(intervalRef.current);
    }, [loadData]);

    const generateBill = async (order) => {
        try {
            await api.post("/api/billing/generate", null, {
                params: { orderId: order.orderId }
            });

            toastr.success(`Bill generated for Order #${order.orderId}`);
            setSelectedOrder(null);
            loadData();
        } catch (err) {
            console.error("Generate bill error:", err);
            const message =
                err.response?.data?.message ||
                (typeof err.response?.data === "string"
                    ? err.response.data
                    : "Failed to generate bill");
            toastr.error(message);
        }
    };

    const getPaymentBadge = (paymentStatus) => {
        if (paymentStatus === "PAID")
            return <span className="badge bg-success ms-2">PAID</span>;

        if (paymentStatus === "UNPAID")
            return <span className="badge bg-warning text-dark ms-2">UNPAID</span>;

        return <span className="badge bg-secondary ms-2">NO BILL</span>;
    };

    const getBadgeClass = (status) => {
        switch (status) {
            case "DELIVERED":
                return "bg-dark";
            case "READY":
                return "bg-success";
            case "IN_PREPARATION":
                return "bg-primary";
            case "PENDING":
                return "bg-warning text-dark";
            default:
                return "bg-secondary";
        }
    };

    // Summary metrics
    const activeOrdersCount = orders.filter(
        (o) => paymentStatusMap[o.orderId] !== "PAID"
    ).length;
    const unpaidCount = orders.filter(
        (o) => paymentStatusMap[o.orderId] === "UNPAID"
    ).length;
    const paidOrders = orders.filter(
        (o) => paymentStatusMap[o.orderId] === "PAID"
    );
    const paidRevenue = paidOrders.reduce(
        (sum, o) => sum + Number(o.totalAmount || 0),
        0
    );

    const filteredOrders = orders.filter((order) => {
        const paymentStatus = paymentStatusMap[order.orderId];
        if (filterTab === "ACTIVE" && paymentStatus === "PAID") return false;
        if (filterTab === "PAID" && paymentStatus !== "PAID") return false;

        if (searchText.trim()) {
            const q = searchText.trim().toLowerCase();
            const matchesOrder = String(order.orderId).includes(q);
            const matchesTable = String(order.tableId).includes(q);
            const matchesStatus = order.status?.toLowerCase().includes(q);
            return matchesOrder || matchesTable || matchesStatus;
        }
        return true;
    });

    return (
        <div className="container mt-4">
            <div className="d-flex flex-wrap justify-content-between align-items-center mb-4 gap-2">
                <h4 className="mb-0">📦 Orders & Billing Overview</h4>
                <button
                    className="btn btn-sm btn-outline-secondary"
                    onClick={loadData}
                >
                    🔄 Refresh
                </button>
            </div>

            {/* KPI SUMMARY CARDS */}
            <div className="row g-3 mb-4">
                <div className="col-6 col-md-3">
                    <div className="card shadow-sm border-0 p-3">
                        <small className="text-muted">Active Orders</small>
                        <h4 className="fw-bold mb-0">{activeOrdersCount}</h4>
                    </div>
                </div>
                <div className="col-6 col-md-3">
                    <div className="card shadow-sm border-0 p-3">
                        <small className="text-muted">Awaiting Payment</small>
                        <h4 className="fw-bold text-warning mb-0">{unpaidCount}</h4>
                    </div>
                </div>
                <div className="col-6 col-md-3">
                    <div className="card shadow-sm border-0 p-3">
                        <small className="text-muted">Paid Orders</small>
                        <h4 className="fw-bold text-success mb-0">{paidOrders.length}</h4>
                    </div>
                </div>
                <div className="col-6 col-md-3">
                    <div className="card shadow-sm border-0 p-3">
                        <small className="text-muted">Collected Order Value</small>
                        <h4 className="fw-bold text-primary mb-0">
                            ₹ {paidRevenue.toFixed(2)}
                        </h4>
                    </div>
                </div>
            </div>

            {/* FILTER TABS & SEARCH */}
            <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-4">
                <div className="btn-group">
                    <button
                        className={`btn btn-sm ${
                            filterTab === "ACTIVE" ? "btn-dark" : "btn-outline-dark"
                        }`}
                        onClick={() => setFilterTab("ACTIVE")}
                    >
                        Active / Unpaid ({activeOrdersCount})
                    </button>
                    <button
                        className={`btn btn-sm ${
                            filterTab === "PAID" ? "btn-success" : "btn-outline-success"
                        }`}
                        onClick={() => setFilterTab("PAID")}
                    >
                        Paid History ({paidOrders.length})
                    </button>
                    <button
                        className={`btn btn-sm ${
                            filterTab === "ALL" ? "btn-primary" : "btn-outline-primary"
                        }`}
                        onClick={() => setFilterTab("ALL")}
                    >
                        All ({orders.length})
                    </button>
                </div>

                <input
                    type="text"
                    className="form-control form-control-sm"
                    style={{ maxWidth: "240px" }}
                    placeholder="Search Order #, Table #, Status"
                    value={searchText}
                    onChange={(e) => setSearchText(e.target.value)}
                />
            </div>

            {filteredOrders.length === 0 ? (
                <div className="alert alert-info">
                    No orders match the current filter.
                </div>
            ) : (
                <div className="row">
                    {filteredOrders.map((order) => {
                        const paymentStatus = paymentStatusMap[order.orderId];
                        return (
                            <div key={order.orderId} className="col-md-3 mb-4">
                                <div
                                    className="card shadow-sm h-100"
                                    style={{ borderRadius: "14px", cursor: "pointer" }}
                                    onClick={() => setSelectedOrder(order)}
                                >
                                    <div className="card-body">
                                        <h6 className="fw-bold">Table {order.tableId}</h6>
                                        <p className="mb-1">Order #{order.orderId}</p>

                                        <div>
                                            <span className={`badge ${getBadgeClass(order.status)}`}>
                                                {order.status}
                                            </span>
                                            {getPaymentBadge(paymentStatus)}
                                        </div>

                                        <p className="text-muted mt-2 mb-1">
                                            {order.items?.length || 0} items
                                        </p>
                                        <p className="fw-bold text-success mb-0">
                                            ₹ {Number(order.totalAmount || 0).toFixed(2)}
                                        </p>
                                    </div>
                                </div>
                            </div>
                        );
                    })}
                </div>
            )}

            {/* MODAL */}
            {selectedOrder && (() => {
                const paymentStatus = paymentStatusMap[selectedOrder.orderId];
                const showGenerateButton =
                    selectedOrder.status === "DELIVERED" && paymentStatus !== "PAID";
                const enableGenerateButton = paymentStatus === undefined;

                return (
                    <div
                        className="modal show fade d-block"
                        style={{ background: "rgba(0,0,0,0.6)" }}
                    >
                        <div className="modal-dialog modal-lg modal-dialog-centered">
                            <div className="modal-content">
                                <div className="modal-header">
                                    <h5 className="modal-title">
                                        Order #{selectedOrder.orderId} | Table {selectedOrder.tableId}
                                    </h5>
                                    <button
                                        className="btn-close"
                                        onClick={() => setSelectedOrder(null)}
                                    />
                                </div>

                                <div className="modal-body">
                                    {selectedOrder.items.map((item, i) => (
                                        <div
                                            key={i}
                                            className="d-flex justify-content-between border-bottom pb-2 mb-2"
                                        >
                                            <span>{item.menuName}</span>
                                            <span>Qty: {item.quantity}</span>
                                        </div>
                                    ))}
                                    <div className="d-flex justify-content-between fw-bold mt-3">
                                        <span>Order Subtotal</span>
                                        <span className="text-success">
                                            ₹ {Number(selectedOrder.totalAmount || 0).toFixed(2)}
                                        </span>
                                    </div>
                                </div>

                                <div className="modal-footer">
                                    {showGenerateButton && (
                                        <button
                                            className="btn btn-success w-100"
                                            disabled={!enableGenerateButton}
                                            onClick={() => generateBill(selectedOrder)}
                                        >
                                            {paymentStatus === "UNPAID"
                                                ? "Waiting for Payment"
                                                : "Generate Bill"}
                                        </button>
                                    )}
                                </div>
                            </div>
                        </div>
                    </div>
                );
            })()}
        </div>
    );
}

export default AdminViewOrders;
