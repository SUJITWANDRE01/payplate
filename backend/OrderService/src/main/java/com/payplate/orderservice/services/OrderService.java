package com.payplate.orderservice.services;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.payplate.orderservice.entities.OrderItem;
import com.payplate.orderservice.entities.OrderStatus;
import com.payplate.orderservice.entities.Orders;
import com.payplate.orderservice.entities.ServingTable;
import com.payplate.orderservice.repositories.OrderItemRepository;
import com.payplate.orderservice.repositories.OrderRepository;
import com.payplate.orderservice.repositories.OrderStatusRepository;
import com.payplate.orderservice.repositories.ServingTableRepository;

@Service
public class OrderService {

	private static final int STATUS_PENDING = 1;
	private static final Set<String> NON_EDITABLE_STATUSES = Set.of("READY", "DELIVERED");
	private static final Map<String, Integer> STATUS_RANK = Map.of(
			"PENDING", 1,
			"IN_PREPARATION", 2,
			"READY", 3,
			"DELIVERED", 4);

	@Autowired
	private OrderRepository orderRepository;

	@Autowired
	private ServingTableRepository servingTableRepository;

	@Autowired
	private OrderStatusRepository orderStatusRepository;

	@Autowired
	private OrderItemRepository orderItemRepository;

	@Transactional
	public Orders confirmOrder(Orders order, Integer authUserId, String authRole) {
		if (order.getOrderItems() == null || order.getOrderItems().isEmpty()) {
			throw new IllegalArgumentException("Order must contain at least one item");
		}
		if ("User".equals(authRole) && authUserId != null) {
			order.setUserid(authUserId);
		}
		if (order.getUserid() <= 0) {
			throw new IllegalArgumentException("Valid userid is required");
		}

		// Lock table row to prevent concurrent double-booking
		ServingTable table = servingTableRepository
				.findByIdForUpdate(order.getTableid())
				.orElseThrow(() -> new IllegalArgumentException("Table not found: " + order.getTableid()));

		if (!"AVAILABLE".equalsIgnoreCase(table.getStatus())) {
			throw new IllegalStateException("Selected table is currently occupied");
		}

		order.setOrderdatetime(LocalDateTime.now());
		order.setOrderstatusid(STATUS_PENDING);

		BigDecimal total = BigDecimal.ZERO;
		for (OrderItem item : order.getOrderItems()) {
			if (item.getQuantity() <= 0) {
				throw new IllegalArgumentException("Item quantity must be greater than zero");
			}
			BigDecimal unitPrice = orderRepository.findMenuPriceById(item.getMenuid())
					.orElseThrow(() -> new IllegalArgumentException("Menu item not found: " + item.getMenuid()));
			BigDecimal lineTotal = unitPrice
					.multiply(BigDecimal.valueOf(item.getQuantity()))
					.setScale(2, RoundingMode.HALF_UP);

			item.setOrders(order);
			item.setTotaldishprice(lineTotal.doubleValue());
			total = total.add(lineTotal);
		}
		order.setTotalamount(total.setScale(2, RoundingMode.HALF_UP).doubleValue());

		Orders savedOrder = orderRepository.save(order);

		table.setStatus("OCCUPIED");
		servingTableRepository.save(table);

		return savedOrder;
	}

	public List<ServingTable> getAllTables() {
		return servingTableRepository.findAll();
	}

	@SuppressWarnings("unchecked")
	public List<Map<String, Object>> getKitchenOrders() {
		List<Object[]> rows = orderRepository.getKitchenOrders();
		Map<Integer, Map<String, Object>> orderMap = new LinkedHashMap<>();

		for (Object[] r : rows) {
			int orderId = ((Number) r[0]).intValue();

			orderMap.putIfAbsent(orderId, new HashMap<>());
			Map<String, Object> order = orderMap.get(orderId);

			order.putIfAbsent("orderId", orderId);
			order.putIfAbsent("tableId", r[1]);
			order.putIfAbsent("status", r[2]);
			order.putIfAbsent("totalAmount", r[5]);
			order.putIfAbsent("orderstatusid", r[6]);
			order.putIfAbsent("orderDateTime", r[7]);
			order.putIfAbsent("items", new ArrayList<>());

			List<Map<String, Object>> items = (List<Map<String, Object>>) order.get("items");

			Map<String, Object> item = new HashMap<>();
			item.put("menuName", r[3]);
			item.put("quantity", r[4]);

			items.add(item);
		}

		return new ArrayList<>(orderMap.values());
	}

	public List<OrderStatus> getAllOrderStatus() {
		return orderStatusRepository.findAll();
	}

	public List<Map<String, Object>> getOrdersByUser(int userid) {
		List<Orders> orders = orderRepository.findByUserid(userid);
		List<Map<String, Object>> result = new ArrayList<>();

		for (Orders o : orders) {
			OrderStatus status = orderStatusRepository
					.findById(o.getOrderstatusid())
					.orElse(null);

			Map<String, Object> map = new HashMap<>();
			map.put("orderid", o.getOrderid());
			map.put("tableid", o.getTableid());
			map.put("orderdatetime", o.getOrderdatetime());
			map.put("totalamount", o.getTotalamount());
			map.put("orderItems", o.getOrderItems());
			map.put("statusname", status != null ? status.getStatusname() : "PENDING");

			result.add(map);
		}

		return result;
	}

	@Transactional
	public void updateOrder(Map<String, Object> data, Integer authUserId, String authRole) {
		int orderid = ((Number) data.get("orderid")).intValue();
		int menuid = ((Number) data.get("menuid")).intValue();
		int quantityChange = ((Number) data.get("quantity")).intValue();

		Orders order = orderRepository.findById(orderid)
				.orElseThrow(() -> new IllegalArgumentException("Order not found"));

		if (!"Admin".equals(authRole) && authUserId != null && order.getUserid() != authUserId) {
			throw new SecurityException("Cannot modify another user's order");
		}

		OrderStatus currentStatus = orderStatusRepository.findById(order.getOrderstatusid()).orElse(null);
		if (currentStatus != null && NON_EDITABLE_STATUSES.contains(currentStatus.getStatusname())) {
			throw new IllegalStateException("Order is already " + currentStatus.getStatusname() + " and cannot be modified");
		}

		BigDecimal unitPrice = orderRepository.findMenuPriceById(menuid)
				.orElseThrow(() -> new IllegalArgumentException("Menu item not found: " + menuid));

		Optional<OrderItem> optItem = orderItemRepository.findByOrders_OrderidAndMenuid(orderid, menuid);

		if (optItem.isPresent()) {
			OrderItem item = optItem.get();
			int newQty = item.getQuantity() + quantityChange;

			if (newQty <= 0) {
				long remaining = orderItemRepository.findByOrders_Orderid(orderid).size();
				if (remaining <= 1) {
					throw new IllegalArgumentException("Order must contain at least one item");
				}
				orderItemRepository.delete(item);
			} else {
				BigDecimal lineTotal = unitPrice
						.multiply(BigDecimal.valueOf(newQty))
						.setScale(2, RoundingMode.HALF_UP);
				item.setQuantity(newQty);
				item.setTotaldishprice(lineTotal.doubleValue());
				orderItemRepository.save(item);
			}
		} else {
			if (quantityChange <= 0) {
				throw new IllegalArgumentException("Quantity for new item must be positive");
			}
			BigDecimal lineTotal = unitPrice
					.multiply(BigDecimal.valueOf(quantityChange))
					.setScale(2, RoundingMode.HALF_UP);

			OrderItem item = new OrderItem();
			item.setOrders(order);
			item.setMenuid(menuid);
			item.setQuantity(quantityChange);
			item.setTotaldishprice(lineTotal.doubleValue());
			orderItemRepository.save(item);
		}

		BigDecimal total = orderItemRepository
				.findByOrders_Orderid(orderid)
				.stream()
				.map(i -> BigDecimal.valueOf(i.getTotaldishprice()))
				.reduce(BigDecimal.ZERO, BigDecimal::add)
				.setScale(2, RoundingMode.HALF_UP);

		order.setTotalamount(total.doubleValue());
		orderRepository.save(order);
	}

	@Transactional
	public void updateOrderStatus(int orderid, int statusid) {
		Orders order = orderRepository.findById(orderid)
				.orElseThrow(() -> new IllegalArgumentException("Order not found"));

		OrderStatus currentStatus = orderStatusRepository.findById(order.getOrderstatusid()).orElse(null);
		OrderStatus targetStatus = orderStatusRepository.findById(statusid)
				.orElseThrow(() -> new IllegalArgumentException("Invalid order status: " + statusid));

		int currentRank = currentStatus != null ? STATUS_RANK.getOrDefault(currentStatus.getStatusname(), 0) : 0;
		int targetRank = STATUS_RANK.getOrDefault(targetStatus.getStatusname(), 0);
		if (targetRank < currentRank) {
			throw new IllegalStateException("Cannot transition order backwards from "
					+ currentStatus.getStatusname() + " to " + targetStatus.getStatusname());
		}

		order.setOrderstatusid(statusid);
		orderRepository.save(order);
	}

	public Orders getOrderById(int orderid) {
		return orderRepository.findById(orderid)
				.orElseThrow(() -> new IllegalArgumentException("Order not found"));
	}

	@Transactional
	public void releaseTable(int orderId, Integer authUserId, String authRole) {
		Orders order = orderRepository.findById(orderId)
				.orElseThrow(() -> new IllegalArgumentException("Order not found"));

		if ("User".equals(authRole) && authUserId != null && order.getUserid() != authUserId) {
			throw new SecurityException("Cannot release another user's table");
		}

		ServingTable table = servingTableRepository
				.findById(order.getTableid())
				.orElseThrow(() -> new IllegalArgumentException("Table not found"));

		table.setStatus("AVAILABLE");
		servingTableRepository.save(table);
	}
}
