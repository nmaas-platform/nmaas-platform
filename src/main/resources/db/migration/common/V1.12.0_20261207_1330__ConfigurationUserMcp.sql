alter table configuration add column chat_user_mcp_enabled boolean not null default true;
alter table configuration add column chat_user_mcp_servers_limit integer not null default 5;
