using BillingService.Models;
using Microsoft.EntityFrameworkCore;

namespace BillingService.Services
{
    public class BillingServiceLogic
    {
        private const decimal TaxRate = 0.05m;
        private readonly BillingDbContext _context;

        public BillingServiceLogic(BillingDbContext context)
        {
            _context = context;
        }

        // Generate bill ONLY ONCE using authoritative order total from database
        public Bill GenerateBill(int orderId)
        {
            bool exists = _context.Bills.Any(b => b.Orderid == orderId);
            if (exists)
            {
                throw new InvalidOperationException("Bill already generated");
            }

            var order = _context.Orders.FirstOrDefault(o => o.Orderid == orderId)
                ?? throw new KeyNotFoundException("Order not found");

            var status = _context.OrderStatuses.FirstOrDefault(s => s.Orderstatusid == order.Orderstatusid);
            if (status == null || !"DELIVERED".Equals(status.Statusname, StringComparison.OrdinalIgnoreCase))
            {
                throw new InvalidOperationException("Bill can only be generated for DELIVERED orders");
            }

            decimal billAmount = Math.Round((decimal)order.Totalamount, 2, MidpointRounding.AwayFromZero);
            if (billAmount <= 0m)
            {
                throw new InvalidOperationException("Order total amount must be greater than zero");
            }

            DateTime now = DateTime.Now;

            decimal tax = Math.Round(billAmount * TaxRate, 2, MidpointRounding.AwayFromZero);

            var discount = _context.Discounts
                .Where(d =>
                    (decimal)d.MinAmt <= billAmount &&
                    (d.Startdatetime == null || d.Startdatetime <= now) &&
                    (d.Enddatetime == null || d.Enddatetime >= now)
                )
                .OrderByDescending(d => d.MinAmt)
                .FirstOrDefault();

            decimal discountValue = discount != null
                ? Math.Round(billAmount * (decimal)discount.Discount1 / 100m, 2, MidpointRounding.AwayFromZero)
                : 0m;

            decimal netAmount = Math.Max(0m, Math.Round(billAmount + tax - discountValue, 2, MidpointRounding.AwayFromZero));

            var bill = new Bill
            {
                Orderid = orderId,
                Generateddate = now,
                Billamount = (double)billAmount,
                Tax = (double)tax,
                Discountid = discount?.Discountid,
                Netamount = (double)netAmount,
                Paymentstatus = "UNPAID"
            };

            _context.Bills.Add(bill);
            _context.SaveChanges();

            return bill;
        }

        public Bill GetBillByOrderId(int orderId, int? callerUserId, bool isAdmin)
        {
            var bill = _context.Bills.FirstOrDefault(b => b.Orderid == orderId)
                ?? throw new KeyNotFoundException("Bill not generated yet");

            if (!isAdmin && callerUserId.HasValue)
            {
                var order = _context.Orders.FirstOrDefault(o => o.Orderid == orderId);
                if (order != null && order.Userid != callerUserId.Value)
                {
                    throw new UnauthorizedAccessException("You cannot view another user's bill");
                }
            }

            return bill;
        }

        public Dictionary<int, string> GetPaymentStatusMap()
        {
            return _context.Bills
                .GroupBy(b => b.Orderid)
                .ToDictionary(
                    g => g.Key,
                    g => g.OrderByDescending(b => b.Billid).First().Paymentstatus
                );
        }

        public void PayBill(int orderId, int? callerUserId, bool isAdmin)
        {
            var bill = _context.Bills.FirstOrDefault(b => b.Orderid == orderId)
                ?? throw new KeyNotFoundException("Bill not found");

            var order = _context.Orders.FirstOrDefault(o => o.Orderid == orderId);

            if (!isAdmin && callerUserId.HasValue && order != null && order.Userid != callerUserId.Value)
            {
                throw new UnauthorizedAccessException("You cannot pay another user's bill");
            }

            if ("PAID".Equals(bill.Paymentstatus, StringComparison.OrdinalIgnoreCase))
            {
                throw new InvalidOperationException("Bill is already paid");
            }

            using var tx = _context.Database.IsRelational()
                ? _context.Database.BeginTransaction()
                : null;

            bill.Paymentstatus = "PAID";

            if (order != null)
            {
                var table = _context.ServingTables.FirstOrDefault(t => t.Tableid == order.Tableid);
                if (table != null)
                {
                    table.Status = "AVAILABLE";
                }
            }

            _context.SaveChanges();
            tx?.Commit();
        }
    }
}
