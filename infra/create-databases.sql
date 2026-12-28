-- One database and one user for each new service. Who enters one cannot enter the others, and the site cannot read theirs by mistake:
-- the services talk only through Kafka. The database of the site stays as it is. Run by create-databases.sh.
\getenv reading_password READING_PASSWORD
\getenv collection_password COLLECTION_PASSWORD

SELECT 'CREATE ROLE jobfinder_reading LOGIN' WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'jobfinder_reading') \gexec
SELECT 'CREATE ROLE jobfinder_collection LOGIN' WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'jobfinder_collection') \gexec
ALTER ROLE jobfinder_reading PASSWORD :'reading_password';
ALTER ROLE jobfinder_collection PASSWORD :'collection_password';

-- PostgreSQL lets a user give a database only to a role it can act for
GRANT jobfinder_reading, jobfinder_collection TO CURRENT_USER WITH SET TRUE;
SELECT 'CREATE DATABASE jobfinder_reading OWNER jobfinder_reading' WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'jobfinder_reading') \gexec
SELECT 'CREATE DATABASE jobfinder_collection OWNER jobfinder_collection' WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'jobfinder_collection') \gexec

-- By default everybody can enter every database
REVOKE CONNECT ON DATABASE jobfinder FROM PUBLIC;
SET ROLE jobfinder_reading;
REVOKE CONNECT ON DATABASE jobfinder_reading FROM PUBLIC;
RESET ROLE;
SET ROLE jobfinder_collection;
REVOKE CONNECT ON DATABASE jobfinder_collection FROM PUBLIC;
