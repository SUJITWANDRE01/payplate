import { useCallback, useEffect, useState } from "react";
import { useSelector } from "react-redux";
import { useNavigate } from "react-router-dom";
import api, { API_BASE_URL } from "../../api";

function UserOrders() {
  const navigate = useNavigate();
  const userId = useSelector(s => s.user.user?.userid);

  const [orders, setOrders] = useState([]);
  const [menuList, setMenuList] = useState([]);
  const [activeOrder, setActiveOrder] = useState(null);
  const [workingItems, setWorkingItems] = useState([]);

  // ================= FETCH =================
  const fetchOrders = useCallback(async () => {
    if (!userId) return;
    const res = await api.get(`/orders/user/${userId}`);

    const sorted = res.data
      .sort((a, b) => new Date(b.orderdatetime) - new Date(a.orderdatetime))
      .map(o => ({
        ...o,
        orderItems: o.orderItems.map(i => ({
          ...i,
          originalQty: i.quantity,
          price: i.totaldishprice / i.quantity
        }))
      }));

    setOrders(sorted);
  }, [userId]);

  const fetchMenu = useCallback(async () => {
    const res = await api.get("/Menu/getAllMenu");
    setMenuList(res.data);
  }, []);

  useEffect(() => {
    if (userId) {
      fetchOrders();
      fetchMenu();
    }
  }, [userId, fetchOrders, fetchMenu]);

  // ================= OPEN ORDER =================
  const openOrder = (order) => {
    const mergedItems = order.orderItems.map(item => {
      const menu = menuList.find(m => m.menuid === item.menuid);
      return {
        ...item,
        imageUrl: menu?.imageUrl || "",
        menuname: menu?.menuname || item.menuname
      };
    });

    setActiveOrder(order);
    setWorkingItems(JSON.parse(JSON.stringify(mergedItems)));
  };

  // ================= ITEM LOGIC =================
  const increase = (menu) => {
    setWorkingItems(prev => {
      const item = prev.find(i => i.menuid === menu.menuid);

      if (item) {
        return prev.map(i =>
          i.menuid === menu.menuid
            ? {
              ...i,
              quantity: i.quantity + 1,
              totaldishprice: (i.quantity + 1) * i.price
            }
            : i
        );
      }

      return [
        ...prev,
        {
          menuid: menu.menuid,
          menuname: menu.menuname,
          imageUrl: menu.imageUrl,
          price: menu.price,
          quantity: 1,
          originalQty: 0,
          totaldishprice: menu.price
        }
      ];
    });
  };

  const decrease = (menuid) => {
    setWorkingItems(prev =>
      prev
        .map(i =>
          i.menuid === menuid
            ? {
              ...i,
              quantity: i.quantity - 1,
              totaldishprice: (i.quantity - 1) * i.price
            }
            : i
        )
        .filter(i => i.quantity > 0)
    );
  };

  // ================= UPDATE ORDER =================
  const isOrderEditable = (order) =>
    order && order.statusname !== "READY" && order.statusname !== "DELIVERED";

  const updateOrder = async () => {
    if (!isOrderEditable(activeOrder)) {
      alert(`Order is ${activeOrder.statusname}. Update not allowed.`);
      return;
    }

    if (workingItems.length === 0) {
      alert("Order must contain at least one item.");
      return;
    }

    try {
      // Handle removed items (present in original order, removed from workingItems)
      for (const orig of activeOrder.orderItems) {
        const stillPresent = workingItems.find(w => w.menuid === orig.menuid);
        if (!stillPresent && orig.originalQty > 0) {
          await api.post("/orders/update", {
            orderid: activeOrder.orderid,
            menuid: orig.menuid,
            quantity: -orig.originalQty
          });
        }
      }

      // Handle added/updated items
      for (const item of workingItems) {
        const base = item.originalQty || 0;
        const delta = item.quantity - base;

        if (delta !== 0) {
          await api.post("/orders/update", {
            orderid: activeOrder.orderid,
            menuid: item.menuid,
            quantity: delta
          });
        }
      }

      setActiveOrder(null);
      fetchOrders();
    } catch (err) {
      const msg = typeof err.response?.data === "string"
        ? err.response.data
        : "Failed to update order";
      alert(msg);
    }
  };

  const totalAmount = workingItems.reduce(
    (s, i) => s + i.totaldishprice,
    0
  );

  const formatDate = (dt) =>
    new Date(dt).toLocaleDateString("en-IN", {
      day: "2-digit",
      month: "short",
      year: "numeric"
    });

  const formatTime = (dt) =>
    new Date(dt).toLocaleTimeString("en-IN", {
      hour: "2-digit",
      minute: "2-digit"
    });

  const statusBadge = (status) => {
    switch (status) {
      case "PENDING": return "bg-warning";
      case "IN_PREPARATION": return "bg-primary";
      case "READY": return "bg-success";
      case "DELIVERED": return "bg-dark";
      default: return "bg-secondary";
    }
  };


  //----------view bill-------------
  const viewBill = async (orderId) => {
    try {
      // check if bill exists
      await api.get(`/api/billing/by-order/${orderId}`);

      // if exists → redirect
      navigate(`/user/viewbill/${orderId}`);

    } catch {
      alert("Bill not generated yet. Please wait.");
    }
  };

  // ================= UI =================
  return (
    <div className="container mt-4">

      <h4 className="mb-3">🧾 My Orders</h4>

      {orders.length === 0 && (
        <div className="alert alert-info">
          You have not placed any orders yet.
        </div>
      )}

      {orders.map(order => (
        <div
          key={order.orderid}
          className="card mb-3 shadow-sm"
          onClick={() => openOrder(order)}
          style={{ cursor: "pointer" }}
        >
          <div className="card-body">
            <div className="d-flex justify-content-between align-items-start">

              {/* LEFT SIDE */}
              <div>
                <h6 className="fw-bold mb-1">
                  Order #{order.orderid}
                </h6>

                <div className="text-muted small">
                  Table {order.tableid}
                </div>

                <div className="text-muted small">
                  📅 {formatDate(order.orderdatetime)} &nbsp; | &nbsp;
                  ⏰ {formatTime(order.orderdatetime)}
                </div>
              </div>

              {/* RIGHT SIDE */}
              <div className="text-end">
                <span className={`badge ${statusBadge(order.statusname)}`}>
                  {order.statusname}
                </span>

                <div className="fw-bold text-success mt-2">
                  ₹ {order.totalamount}
                </div>

                <button
                  className="btn btn-sm btn-outline-primary mt-2"
                  onClick={(e) => {
                    e.stopPropagation(); // prevent opening order editor
                    viewBill(order.orderid);
                  }}
                >
                  View Bill
                </button>

              </div>

            </div>
          </div>
        </div>
      ))}

      {/* ================= FULL SCREEN ORDER ================= */}
      {activeOrder && (
        <div style={{
          position: "fixed",
          inset: 0,
          background: "#fff",
          zIndex: 1000,
          display: "flex",
          flexDirection: "column"
        }}>

          {/* HEADER */}
          <div className="p-3 text-white"
            style={{ background: "linear-gradient(135deg,#667eea,#764ba2)" }}>
            Order #{activeOrder.orderid} | Table {activeOrder.tableid}
          </div>

          {/* ITEMS */}
          <div style={{ flex: 1, overflowY: "auto", padding: 12 }}>
            {workingItems.map(item => (
              <div key={item.menuid} className="card mb-2">
                <div className="card-body d-flex gap-3">
                  <img
                    src={`${API_BASE_URL}${item.imageUrl}`}
                    alt=""
                    style={{ width: 70, height: 70, borderRadius: 8 }}
                  />

                  <div className="flex-grow-1">
                    <b>{item.menuname}</b>
                    <div>₹ {item.price}</div>

                    <div className="d-flex gap-2 mt-2">
                      <button
                        className="btn btn-sm btn-light"
                        disabled={
                          !isOrderEditable(activeOrder) ||
                          (activeOrder.statusname !== "PENDING" && item.quantity <= item.originalQty)
                        }
                        onClick={() => decrease(item.menuid)}
                      >−</button>

                      <span>{item.quantity}</span>

                      <button
                        className="btn btn-sm btn-success"
                        disabled={!isOrderEditable(activeOrder)}
                        onClick={() => increase(item)}
                      >+</button>

                      <span className="badge bg-primary">
                        Base {item.originalQty}
                      </span>
                    </div>
                  </div>

                  <b>₹ {item.totaldishprice}</b>
                </div>
              </div>
            ))}

            <hr />

            {/* ADD MORE */}
            {isOrderEditable(activeOrder) && (
              <>
                <h6>Add More</h6>
                {menuList.map(menu => (
                  <div key={menu.menuid}
                    className="d-flex justify-content-between mb-2">
                    <span>{menu.menuname}</span>
                    <button
                      className="btn btn-sm btn-outline-success"
                      onClick={() => increase(menu)}
                    >
                      + Add
                    </button>
                  </div>
                ))}
              </>
            )}
          </div>

          {/* FOOTER */}
          <div className="p-3 border-top d-flex justify-content-between">
            <b>Total: ₹ {totalAmount}</b>
            <div>
              <button
                className="btn btn-secondary me-2"
                onClick={() => setActiveOrder(null)}
              >
                Close
              </button>
              {isOrderEditable(activeOrder) && (
                <button
                  className="btn btn-success"
                  onClick={updateOrder}
                >
                  Update Order
                </button>
              )}
            </div>
          </div>
        </div>
      )}

    </div>
  );
}

export default UserOrders;
