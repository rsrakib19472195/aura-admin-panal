# GRANDS SMP Discord Bot

A private Discord welcome bot based on the supplied MISTERA SMP reference video, rebranded as GRANDS SMP.

## Features
- Sends a welcome embed when a member joins the configured server.
- Uses the server icon as the embed thumbnail.
- Links Rules & Guidelines, Gamertag Approval, and General Chat channels.
- Runs only for the configured `GUILD_ID`.

## Setup
1. Create a Discord application and bot in the Discord Developer Portal.
2. Enable the **Server Members Intent** for the bot.
3. Invite it to your server with `View Channels`, `Send Messages`, and `Embed Links` permissions.
4. Copy `.env.example` to `.env` and fill in the bot token, server ID, and channel IDs.
5. Run `npm install` and `npm start` on a Node.js 20+ host.

Never commit `.env` or share your bot token. The banner artwork/animation and final exact visual polish are the next implementation stage; channel IDs and the original logo/banner asset are needed to finish the exact reference look.
