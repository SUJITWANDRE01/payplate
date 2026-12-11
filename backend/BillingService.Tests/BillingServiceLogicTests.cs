using BillingService.Models;
using BillingService.Services;
using Microsoft.EntityFrameworkCore;
using Xunit;

namespace BillingService.Tests;

public class BillingServiceLogicTests
{
    private static BillingDbContext CreateContext()
    {
        var options = new DbContextOptionsBuilder<BillingDbContext>()
            .UseInMemoryDatabase(Guid.NewGuid().ToString())
            .Options;

        var ctx = new BillingDbContext(options);
        ctx.OrderStatuses.AddRange(
            new OrderStatusRecord { Orderstatusid = 1, Statusname = "PENDING" },
            new OrderStatusRecord { Orderstatusid = 4, Statusname = "DELIVERED" }
        );
        ctx.ServingTables.Add(new ServingTableRecord { Tableid = 1, Status = "OCCUPIED" });
        ctx.SaveChanges();
        return ctx;
    }

    [Fact]
    public void GenerateBill_RejectsNonDeliveredOrder()
    {
        using var ctx = CreateContext();
        ctx.Orders.Add(new OrderRecord
        {
            Orderid = 10,
            Userid = 4,
            Tableid = 1,
            Orderstatusid = 1,
            Orderdatetime = DateTime.Now,
            Totalamount = 500
        });
        ctx.SaveChanges();

        var service = new BillingServiceLogic(ctx);

        Assert.Throws<InvalidOperationException>(() => service.GenerateBill(10));
    }

    [Fact]
    public void GenerateBill_CalculatesTaxAndDiscountFromOrderTotal()
    {
        using var ctx = CreateContext();
        ctx.Orders.Add(new OrderRecord
        {
            Orderid = 11,
            Userid = 4,
            Tableid = 1,
            Orderstatusid = 4,
            Orderdatetime = DateTime.Now,
            Totalamount = 600
        });
        ctx.Discounts.Add(new Discount
        {
            Discountid = 1,
            MinAmt = 500,
            Discount1 = 10,
            Startdatetime = DateTime.Now.AddDays(-1),
            Enddatetime = DateTime.Now.AddDays(1)
        });
        ctx.SaveChanges();

        var service = new BillingServiceLogic(ctx);
        var bill = service.GenerateBill(11);

        Assert.Equal(600, bill.Billamount);
        Assert.Equal(30, bill.Tax);
        Assert.Equal(570, bill.Netamount); // 600 + 30 - 60
        Assert.Equal("UNPAID", bill.Paymentstatus);
        Assert.Throws<InvalidOperationException>(() => service.GenerateBill(11));
    }

    [Fact]
    public void PayBill_EnforcesOwnershipAndReleasesTable()
    {
        using var ctx = CreateContext();
        ctx.Orders.Add(new OrderRecord
        {
            Orderid = 12,
            Userid = 4,
            Tableid = 1,
            Orderstatusid = 4,
            Orderdatetime = DateTime.Now,
            Totalamount = 400
        });
        ctx.SaveChanges();

        var service = new BillingServiceLogic(ctx);
        service.GenerateBill(12);

        Assert.Throws<UnauthorizedAccessException>(() => service.PayBill(12, callerUserId: 99, isAdmin: false));

        service.PayBill(12, callerUserId: 4, isAdmin: false);

        var bill = ctx.Bills.Single(b => b.Orderid == 12);
        var table = ctx.ServingTables.Single(t => t.Tableid == 1);
        Assert.Equal("PAID", bill.Paymentstatus);
        Assert.Equal("AVAILABLE", table.Status);
    }

    [Fact]
    public void AddFeedback_PreventsDuplicateAndInvalidRating()
    {
        using var ctx = CreateContext();
        ctx.Orders.Add(new OrderRecord
        {
            Orderid = 13,
            Userid = 4,
            Tableid = 1,
            Orderstatusid = 4,
            Orderdatetime = DateTime.Now,
            Totalamount = 300
        });
        ctx.SaveChanges();

        var feedbackService = new FeedbackService(ctx);

        Assert.Throws<ArgumentException>(() => feedbackService.AddFeedback(new Feedback
        {
            Userid = 4,
            Orderid = 13,
            Rating = 6,
            Comments = "Too high"
        }));

        feedbackService.AddFeedback(new Feedback
        {
            Userid = 4,
            Orderid = 13,
            Rating = 5,
            Comments = "Great!"
        });

        Assert.Throws<InvalidOperationException>(() => feedbackService.AddFeedback(new Feedback
        {
            Userid = 4,
            Orderid = 13,
            Rating = 4,
            Comments = "Duplicate"
        }));
    }
}
