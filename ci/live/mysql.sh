# Disposable database on the isolated GitHub-hosted runner.
set -euo pipefail
sudo systemctl start mysql
admin() { MYSQL_PWD=root mysql -uroot "$@"; }
PERK_DB_PASSWORD=$(openssl rand -hex 16)
export PERK_DB_PASSWORD
echo "::add-mask::$PERK_DB_PASSWORD"
admin <<SQL
CREATE DATABASE mcperks_ci;
CREATE USER 'perk_ci'@'localhost' IDENTIFIED BY '$PERK_DB_PASSWORD' REQUIRE SSL;
GRANT ALL ON mcperks_ci.* TO 'perk_ci'@'localhost';
SQL
python3 ci/live/run.py mysql
# A silent fallback to SQLite must not count as a MySQL pass.
MYSQL_PWD="$PERK_DB_PASSWORD" mysqldump -h 127.0.0.1 --ssl-mode=REQUIRED -u perk_ci --no-tablespaces --no-create-info mcperks_ci |
    grep -iF 'a3fee217-77dc-343c-9975-9cf4c124f713' > /dev/null
