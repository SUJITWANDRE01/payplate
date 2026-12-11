using System.Security.Claims;
using BillingService.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace BillingService.Controllers
{
    [ApiController]
    [Route("api/billing")]
    [Authorize]
    public class BillingController : ControllerBase
    {
        private readonly BillingServiceLogic _billingService;

        public BillingController(BillingServiceLogic billingService)
        {
            _billingService = billingService;
        }

        [HttpPost("generate")]
        [Authorize(Roles = "Admin")]
        public IActionResult GenerateBill([FromQuery] int orderId)
        {
            try
            {
                var bill = _billingService.GenerateBill(orderId);
                return Ok(bill);
            }
            catch (KeyNotFoundException ex)
            {
                return NotFound(ex.Message);
            }
            catch (InvalidOperationException ex)
            {
                return BadRequest(new { message = ex.Message });
            }
        }

        [HttpGet("by-order/{orderId}")]
        [Authorize(Roles = "User,Admin")]
        public IActionResult GetBillByOrder(int orderId)
        {
            try
            {
                var (userId, isAdmin) = GetCallerIdentity();
                var bill = _billingService.GetBillByOrderId(orderId, userId, isAdmin);
                return Ok(bill);
            }
            catch (KeyNotFoundException ex)
            {
                return NotFound(ex.Message);
            }
            catch (UnauthorizedAccessException ex)
            {
                return StatusCode(403, ex.Message);
            }
        }

        [HttpGet("status-map")]
        [Authorize(Roles = "Admin")]
        public IActionResult GetPaymentStatusMap()
        {
            return Ok(_billingService.GetPaymentStatusMap());
        }

        [HttpPut("pay/{orderId}")]
        [Authorize(Roles = "User,Admin")]
        public IActionResult PayBill(int orderId)
        {
            try
            {
                var (userId, isAdmin) = GetCallerIdentity();
                _billingService.PayBill(orderId, userId, isAdmin);
                return Ok("Payment successful");
            }
            catch (KeyNotFoundException ex)
            {
                return NotFound(ex.Message);
            }
            catch (UnauthorizedAccessException ex)
            {
                return StatusCode(403, ex.Message);
            }
            catch (InvalidOperationException ex)
            {
                return BadRequest(new { message = ex.Message });
            }
        }

        private (int? userId, bool isAdmin) GetCallerIdentity()
        {
            string? idClaim = User.FindFirstValue(ClaimTypes.NameIdentifier);
            int? userId = int.TryParse(idClaim, out int parsed) ? parsed : null;
            bool isAdmin = User.IsInRole("Admin");
            return (userId, isAdmin);
        }
    }
}
