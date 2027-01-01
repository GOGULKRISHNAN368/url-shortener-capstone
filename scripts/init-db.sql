\getenv link LINK_PASSWORD
\getenv reader READER_PASSWORD
\getenv analytics ANALYTICS_PASSWORD
CREATE ROLE link_app LOGIN PASSWORD :'link';
CREATE ROLE redirect_reader LOGIN PASSWORD :'reader';
CREATE ROLE analytics_app LOGIN PASSWORD :'analytics';
CREATE DATABASE url_shortener OWNER link_app;
CREATE DATABASE shortly_analytics OWNER analytics_app;
REVOKE ALL ON DATABASE url_shortener FROM PUBLIC;
REVOKE ALL ON DATABASE shortly_analytics FROM PUBLIC;
GRANT CONNECT ON DATABASE url_shortener TO redirect_reader;
\connect url_shortener
GRANT USAGE ON SCHEMA public TO redirect_reader;
SET ROLE link_app;
CREATE SCHEMA redirect_access;
GRANT USAGE ON SCHEMA redirect_access TO redirect_reader;
ALTER DEFAULT PRIVILEGES IN SCHEMA redirect_access GRANT SELECT ON TABLES TO redirect_reader;
RESET ROLE;
ALTER ROLE redirect_reader IN DATABASE url_shortener SET search_path = redirect_access;
