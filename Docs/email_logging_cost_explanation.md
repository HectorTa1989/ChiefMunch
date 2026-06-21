# Email Logging Cost Explanation

**Question:** Do I have to pay for an email service to give each user their own ChiefMunch email?

**Answer:** No, you **do not** have to pay for individual email inboxes for each user! 

You can do this entirely for **free** using a technique called "Catch-all" routing combined with Cloudflare Email Workers. Here is how it works under the hood without costing you money:

1. **Email Sub-addressing (Plus Addressing):** 
   Notice the format of the email: `log+<unique-token>@log.chiefmunch.app`. In standard email protocols, anything after the `+` symbol is ignored by the routing servers, but it is preserved in the email metadata.

2. **Cloudflare Free Email Routing:**
   You set up Cloudflare (which is free) to handle the `@log.chiefmunch.app` domain. Instead of creating a real inbox for every user, you configure a single **"Catch-all" Cloudflare Email Worker**.

3. **The Cloudflare Worker (Serverless function):**
   When *any* email is sent to `@log.chiefmunch.app`, Cloudflare's free worker intercepts it instantly. The worker's code reads the `To:` address, extracts the `<unique-token>` after the `+` sign, parses the receipt text for food data, and then saves it directly to that specific user's database record.

**Cost:** Cloudflare's free tier allows you to process up to **100,000 emails per day** using Workers. So you can support thousands of users forwarding their receipts every day without paying a single cent for email hosting or individual inboxes!
