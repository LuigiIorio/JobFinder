# Carries the data of my local database to the one on AWS, which cannot be reached from my PC. Used once: see copy-database.sh
FROM postgres:18.7
COPY jobfinder.dump /jobfinder.dump
# All or nothing: if the database is not empty it stops and changes nothing
CMD ["pg_restore", "--dbname=jobfinder", "--no-owner", "--no-privileges", "--single-transaction", "--exit-on-error", "/jobfinder.dump"]
