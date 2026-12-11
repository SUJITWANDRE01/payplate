namespace BillingService.Models;

public class OrderRecord
{
    public int Orderid { get; set; }
    public int Userid { get; set; }
    public int Tableid { get; set; }
    public int Orderstatusid { get; set; }
    public DateTime Orderdatetime { get; set; }
    public double Totalamount { get; set; }
}

public class OrderStatusRecord
{
    public int Orderstatusid { get; set; }
    public string? Statusname { get; set; }
}

public class ServingTableRecord
{
    public int Tableid { get; set; }
    public string? Status { get; set; }
}
