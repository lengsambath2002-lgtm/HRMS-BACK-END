import os
from apscheduler.schedulers.blocking import BlockingScheduler
import requests
from bs4 import BeautifulSoup
import psycopg2
from psycopg2.extras import execute_batch
import datetime

# Function to fetch public holidays
def fetch_public_holiday(country, year):
    url = f"https://www.officeholidays.com/countries/{country}/{year}"
    holidays = []
    response = requests.get(url)

    if response.status_code == 200:
        soup = BeautifulSoup(response.content, 'html.parser')
        table = soup.select('table.country-table tbody tr')
        print(f"Found {len(table)} rows of holiday data...")

        for tr in table:
            table_data_list = tr.select("td")
            date = tr.select("td time")[0].attrs['datetime']
            week_day = table_data_list[0].text.strip()
            name = table_data_list[2].select_one("a").text.strip()
            holidays.append({
                "name": name,
                "date": date,
                "day": week_day
            })
    else:
        print(f"Failed to fetch data: {response.status_code}")

    return holidays

# Function to insert holidays into the database
def insert_holidays_into_db(holidays, db_config):
    if not holidays:
        print("No holidays to insert.")
        return

    try:
        conn = psycopg2.connect(
            dbname=db_config['dbname'],
            user=db_config['user'],
            password=db_config['password'],
            host=db_config['host'],
            port=db_config['port']
        )
        cursor = conn.cursor()

        insert_query = """
        INSERT INTO public_holidays (date, name, day) 
        VALUES (%s, %s, %s)
        """
        execute_batch(cursor, insert_query, [(h['date'], h['name'], h['day']) for h in holidays])

        conn.commit()
        print(f"{len(holidays)} holidays successfully inserted into the database.")

    except Exception as e:
        print(f"Failed to insert holidays into the database: {e}")
    finally:
        cursor.close()
        conn.close()

# Scheduled task function
def fetch_and_store_holidays():
    current_year = datetime.datetime.now().year
    country = "cambodia"
    print(f"Fetching holidays for {country} in {current_year}...")
    holidays = fetch_public_holiday(country, current_year)

    db_config = {
        "dbname": os.environ.get("HR_DB_NAME", "hr"),
        "user": os.environ.get("HR_DB_USER", "hr"),
        "password": os.environ["HR_DB_PASSWORD"],
        "host": os.environ.get("HR_DB_HOST", "localhost"),
        "port": os.environ.get("HR_DB_PORT", "5432"),
    }

    if holidays:
        print(f"Found {len(holidays)} holidays. Inserting into the database...")
        insert_holidays_into_db(holidays, db_config)
    else:
        print("No holidays found.")

# Main function to schedule the task
if __name__ == "__main__":
    scheduler = BlockingScheduler()
    scheduler.add_job(fetch_and_store_holidays, 'cron', month=1, day=1, hour=0, minute=0)

    print("Scheduler started. The script will fetch and store holidays yearly on January 1st at midnight.")
    scheduler.start()
