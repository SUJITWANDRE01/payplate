using BillingService.Models;

namespace BillingService.Services
{
    public class FeedbackService
    {
        private readonly BillingDbContext _context;

        public FeedbackService(BillingDbContext context)
        {
            _context = context;
        }

        public List<Feedback> GetAllFeedbacks()
        {
            return _context.Feedbacks
                .OrderByDescending(f => f.Feedbackdate)
                .ToList();
        }

        public Feedback AddFeedback(Feedback feedback)
        {
            if (feedback.Rating is null or < 1 or > 5)
            {
                throw new ArgumentException("Rating must be between 1 and 5");
            }

            var order = _context.Orders.FirstOrDefault(o => o.Orderid == feedback.Orderid)
                ?? throw new KeyNotFoundException("Order not found");

            if (order.Userid != feedback.Userid)
            {
                throw new UnauthorizedAccessException("Cannot submit feedback for another user's order");
            }

            bool duplicate = _context.Feedbacks.Any(f => f.Orderid == feedback.Orderid && f.Userid == feedback.Userid);
            if (duplicate)
            {
                throw new InvalidOperationException("Feedback already submitted for this order");
            }

            feedback.Feedbackdate = DateTime.Now;
            _context.Feedbacks.Add(feedback);
            _context.SaveChanges();
            return feedback;
        }
    }
}
