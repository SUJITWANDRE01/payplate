package com.payplate.orderservice;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.payplate.orderservice.entities.OrderItem;
import com.payplate.orderservice.entities.OrderStatus;
import com.payplate.orderservice.entities.Orders;
import com.payplate.orderservice.entities.ServingTable;
import com.payplate.orderservice.repositories.OrderItemRepository;
import com.payplate.orderservice.repositories.OrderRepository;
import com.payplate.orderservice.repositories.OrderStatusRepository;
import com.payplate.orderservice.repositories.ServingTableRepository;
import com.payplate.orderservice.services.OrderService;

@ExtendWith(MockitoExtension.class)
class OrderServiceBusinessTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ServingTableRepository servingTableRepository;

    @Mock
    private OrderStatusRepository orderStatusRepository;

    @Mock
    private OrderItemRepository orderItemRepository;

    @InjectMocks
    private OrderService orderService;

    @Test
    void confirmOrderUsesAuthoritativeMenuPricesAndMarksTableOccupied() {
        ServingTable table = new ServingTable();
        table.setTableid(1);
        table.setStatus("AVAILABLE");

        OrderItem item = new OrderItem();
        item.setMenuid(1);
        item.setQuantity(2);
        item.setTotaldishprice(1.0); // client-tampered price

        Orders order = new Orders();
        order.setUserid(99);
        order.setTableid(1);
        order.setOrderItems(List.of(item));

        when(servingTableRepository.findByIdForUpdate(1)).thenReturn(Optional.of(table));
        when(orderRepository.findMenuPriceById(1)).thenReturn(Optional.of(new BigDecimal("220.00")));
        when(orderRepository.save(any(Orders.class))).thenAnswer(inv -> inv.getArgument(0));

        Orders saved = orderService.confirmOrder(order, 4, "User");

        assertEquals(4, saved.getUserid());
        assertEquals(440.0, saved.getTotalamount(), 0.001);
        assertEquals(440.0, saved.getOrderItems().get(0).getTotaldishprice(), 0.001);
        assertEquals("OCCUPIED", table.getStatus());
        verify(servingTableRepository).save(table);
    }

    @Test
    void confirmOrderRejectsOccupiedTable() {
        ServingTable table = new ServingTable();
        table.setTableid(2);
        table.setStatus("OCCUPIED");

        OrderItem item = new OrderItem();
        item.setMenuid(1);
        item.setQuantity(1);

        Orders order = new Orders();
        order.setUserid(4);
        order.setTableid(2);
        order.setOrderItems(List.of(item));

        when(servingTableRepository.findByIdForUpdate(2)).thenReturn(Optional.of(table));

        assertThrows(IllegalStateException.class, () -> orderService.confirmOrder(order, 4, "User"));
        verify(orderRepository, never()).save(any());
    }

    @Test
    void updateOrderRejectsReadyOrDeliveredOrders() {
        Orders order = new Orders();
        order.setOrderid(10);
        order.setUserid(4);
        order.setOrderstatusid(3);

        OrderStatus readyStatus = new OrderStatus();
        readyStatus.setOrderstatusid(3);
        readyStatus.setStatusname("READY");

        when(orderRepository.findById(10)).thenReturn(Optional.of(order));
        when(orderStatusRepository.findById(3)).thenReturn(Optional.of(readyStatus));

        assertThrows(IllegalStateException.class,
                () -> orderService.updateOrder(Map.of("orderid", 10, "menuid", 1, "quantity", 1), 4, "User"));
    }

    @Test
    void updateOrderStatusRejectsBackwardTransition() {
        Orders order = new Orders();
        order.setOrderid(11);
        order.setOrderstatusid(4);

        OrderStatus delivered = new OrderStatus();
        delivered.setOrderstatusid(4);
        delivered.setStatusname("DELIVERED");

        OrderStatus pending = new OrderStatus();
        pending.setOrderstatusid(1);
        pending.setStatusname("PENDING");

        when(orderRepository.findById(11)).thenReturn(Optional.of(order));
        when(orderStatusRepository.findById(4)).thenReturn(Optional.of(delivered));
        when(orderStatusRepository.findById(1)).thenReturn(Optional.of(pending));

        assertThrows(IllegalStateException.class, () -> orderService.updateOrderStatus(11, 1));
    }
}
