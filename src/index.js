require("dotenv").config();
const {
  Client, GatewayIntentBits, EmbedBuilder, AttachmentBuilder, Events
} = require("discord.js");

const required = ["DISCORD_TOKEN", "GUILD_ID", "WELCOME_CHANNEL_ID", "RULES_CHANNEL_ID", "GAMERTAG_CHANNEL_ID", "GENERAL_CHANNEL_ID"];
const missing = required.filter((key) => !process.env[key]);
if (missing.length) {
  console.error("Missing environment variables:", missing.join(", "));
  process.exit(1);
}

const client = new Client({ intents: [GatewayIntentBits.Guilds, GatewayIntentBits.GuildMembers] });
const ids = {
  guild: process.env.GUILD_ID,
  welcome: process.env.WELCOME_CHANNEL_ID,
  rules: process.env.RULES_CHANNEL_ID,
  gamertag: process.env.GAMERTAG_CHANNEL_ID,
  general: process.env.GENERAL_CHANNEL_ID
};

function welcomeEmbed(member) {
  return new EmbedBuilder()
    .setColor(0xD71932)
    .setDescription([
      `Welcome <@${member.id}>`,
      "",
      "# 🌌 GRANDS SMP",
      "",
      `🔴 **RULES & GUIDELINES**`,
      `Read and follow <#${ids.rules}>.`,
      "",
      "🔴 **GAMERTAG APPROVAL**",
      `Get your gamertag approved in <#${ids.gamertag}>.`,
      "",
      "🔴 **GENERAL CHAT**",
      `Meet the community and chat in <#${ids.general}>.`,
      "",
      "Enjoy your stay and happy crafting! 🔥"
    ].join("\n"))
    .setThumbnail(member.guild.iconURL({ size: 256 }))
    .setFooter({ text: "GRANDS SMP • Community" })
    .setTimestamp();
}

client.once(Events.ClientReady, (ready) => {
  console.log(`GRANDS SMP bot online as ${ready.user.tag}`);
  ready.user.setPresence({ activities: [{ name: "GRANDS SMP" }], status: "online" });
});

client.on(Events.GuildMemberAdd, async (member) => {
  if (member.guild.id !== ids.guild) return;
  const channel = await member.guild.channels.fetch(ids.welcome).catch(() => null);
  if (!channel || !channel.isTextBased()) {
    console.error("Welcome channel missing or not text-based.");
    return;
  }
  await channel.send({ embeds: [welcomeEmbed(member)] });
});

client.login(process.env.DISCORD_TOKEN);
