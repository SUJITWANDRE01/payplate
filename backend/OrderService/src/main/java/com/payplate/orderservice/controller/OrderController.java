package com.payplate.orderservice.controller;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.payplate.orderservice.entities.OrderStatus;
import com.payplate.orderservice.entities.Orders;
import com.payplate.orderservice.entities.ServingTable;
import com.payplate.orderservice.services.OrderService;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/orders")
public class OrderController {

    @Autowired
    private OrderService orderService;

    @PostMapping("/confirm")
    public Orders confirmOrder(@RequestBody Orders order, HttpServletRequest request) {
        Integer authUserId = (Integer) request.getAttribute("authUserId");
        String authRole = (String) request.getAttribute("authRole");
        return orderService.confirmOrder(order, authUserId, authRole);
    }

    @GetMapping("/servingTables")
    public List<ServingTable> getAllServingTables() {
        return orderService.getAllTables();
    }

    @GetMapping("/kitchen")
    public List<Map<String, Object>> getKitchenOrders() {
        return orderService.getKitchenOrders();
    }

    @GetMapping("/getAllOrderStatus")
    public List<OrderStatus> getAllOrderStatus() {
        return orderService.getAllOrderStatus();
    }

    @GetMapping("/user/{userid}")
    public List<Map<String, Object>> getOrdersByUser(@PathVariable int userid) {
        return orderService.getOrdersByUser(userid);
    }

    @PostMapping("/update")
    public void updateOrder(@RequestBody Map<String, Object> data, HttpServletRequest request) {
        Integer authUserId = (Integer) request.getAttribute("authUserId");
        String authRole = (String) request.getAttribute("authRole");
        orderService.updateOrder(data, authUserId, authRole);
    }

    @PutMapping("/updateStatus")
    public void updateOrderStatus(@RequestBody Map<String, Integer> data) {
        Integer orderId = data.get("orderid");
        Integer statusId = data.get("orderstatusid");
        if (orderId == null || statusId == null) {
            throw new IllegalArgumentException("orderid and orderstatusid are required");
        }
        orderService.updateOrderStatus(orderId, statusId);
    }

    @GetMapping("/{orderid}")
    public ResponseEntity<?> getOrderById(@PathVariable int orderid, HttpServletRequest request) {
        Orders order = orderService.getOrderById(orderid);
        Integer authUserId = (Integer) request.getAttribute("authUserId");
        String authRole = (String) request.getAttribute("authRole");
        if ("User".equals(authRole) && authUserId != null && order.getUserid() != authUserId) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Access denied");
        }
        return ResponseEntity.ok(order);
    }

    @PutMapping("/release-table/{orderId}")
    public void releaseTable(@PathVariable int orderId, HttpServletRequest request) {
        Integer authUserId = (Integer) request.getAttribute("authUserId");
        String authRole = (String) request.getAttribute("authRole");
        orderService.releaseTable(orderId, authUserId, authRole);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> handleBadRequest(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(ex.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<String> handleConflict(IllegalStateException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ex.getMessage());
    }

    @ExceptionHandler(SecurityException.class)
    public ResponseEntity<String> handleForbidden(SecurityException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ex.getMessage());
    }
}
