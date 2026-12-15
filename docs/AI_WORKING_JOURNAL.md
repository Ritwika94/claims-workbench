# AI Working Journal

## 0. Setup
Decided maven, springboot ,react,and H2 database. verified with ai whether its feasible or not for quick completion

## 1. Interaction with ai
Backend: As backend is my most strong point almost designed the backend on own. Ai separated insurance provided class into repairer and adjuster
for better clarity. Some claim calculations logic was taken help from ai.
AI designed message delivery as a transactional outbox table with a RepairerGateway interface. 
After reviewing it, I questioned why it wasn't a real queue such as SQS. AI explained the trade-offs: 
the outbox keeps the message and claim data consistent in one transaction and needs no extra infrastructure, while SQS scales better with many workers. I accepted the outbox for this exercise,
because it runs locally with no AWS account, and decided that in production I'd keep the outbox and publish from it to SQS. Only the gateway class would change.
We had disagreement regarding entities and cols but decided to keep it simple for the demo.
For eg: I questioned where "last activity" should be stored. My view was that it belonged with the 
claim events rather than as a column on the claim. AI explained the trade-off: keeping it on the claim means list, sort and 
the "needs attention" filter read one indexed column, while deriving it from events would need a subquery per claim. 
We accepted the simpler column for this demo, knowing it duplicates the information in the timeline, 
and noted that at larger scale we would revisit this with proper indexes or a summary table.
ReferenceController only returns the people's own details: adjuster name, email, market and authority limit, 
and repairer name, email, market and type

In a larger system I suggested split it into:

1.an AdjusterController, with list, get one, create and edit, and workload (claims per adjuster and their statuses);
2.RepairerController, with list, search by market and type, edit, and the claims they're involved in
3.DashboardController for the exposure and attention numbers.
But ai suggested more frontend works will come for that means more pages. its better to keep it simple. 


Frontend : the pages were suggested by me. basic structure i wrote. AI gave me the code for those where i went wrong.

Test cases : mostly written by ai