
# Whispers API Worker

This Cloudflare Worker keeps the Football-Data.org API token server-side.

1. Create a Football-Data.org account and obtain the API token.
2. Authenticate Wrangler with your Cloudflare account.
3. From this folder, run `wrangler secret put FOOTBALL_DATA_TOKEN` and paste the API token.
4. Run `wrangler deploy`.

Alternatively, configure GitHub secrets `CLOUDFLARE_API_TOKEN` and `CLOUDFLARE_ACCOUNT_ID`, then run the Deploy Whispers API workflow.

The Worker accepts read-only GET requests under /api, whitelists supported routes and query parameters, and caches responses. Never put the provider token in the Android app or Git repository.
