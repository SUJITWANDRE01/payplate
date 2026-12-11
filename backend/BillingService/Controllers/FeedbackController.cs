using System.Security.Claims;
using BillingService.Models;
using BillingService.Services;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace BillingService.Controllers
{
    [ApiController]
    [Route("api/feedbacks")]
    [Authorize]
    public class FeedbackController : ControllerBase
    {
        private readonly FeedbackService _feedbackService;

        public FeedbackController(FeedbackService feedbackService)
        {
            _feedbackService = feedbackService;
        }

        [HttpGet]
        [Authorize(Roles = "Admin")]
        public IActionResult GetAllFeedbacks()
        {
            return Ok(_feedbackService.GetAllFeedbacks());
        }

        [HttpPost]
        [Authorize(Roles = "User")]
        public IActionResult SubmitFeedback([FromBody] Feedback feedback)
        {
            string? idClaim = User.FindFirstValue(ClaimTypes.NameIdentifier);
            if (int.TryParse(idClaim, out int tokenUserId))
            {
                feedback.Userid = tokenUserId;
            }

            if (feedback.Userid <= 0 || feedback.Orderid <= 0)
            {
                return BadRequest("Invalid user or order");
            }

            try
            {
                var saved = _feedbackService.AddFeedback(feedback);
                return Ok(saved);
            }
            catch (ArgumentException ex)
            {
                return BadRequest(ex.Message);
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
                return Conflict(ex.Message);
            }
        }
    }
}
