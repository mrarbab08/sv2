# One-shot schema initializer. The SQL files are baked into the image so the
# Coolify deployment never needs a source bind mount.
#
# Uses the same SQL Server image as the db service (it already ships
# /opt/mssql-tools18/bin/sqlcmd and bash), so no extra registry dependency.
FROM mcr.microsoft.com/mssql/server:2022-latest

COPY database /sql
COPY db-init/entrypoint.sh /init/entrypoint.sh

# Invoked through bash on purpose: no execute bit or chown is needed, so the
# build works whatever the default user of the base image is.
ENTRYPOINT ["/bin/bash", "/init/entrypoint.sh"]
