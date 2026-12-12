# MediTrack

Hospital equipment calibration and breakdown tracker.

**Live demo:** https://meditrack-0u3q.onrender.com/
(Free hosting, so the first load can take about a minute.)

## Problem
Missed calibration and slow breakdown follow-up can put patients at risk.
MediTrack shows which equipment needs attention first.

## Features
- Add, search and delete equipment
- Status: OK, Due soon (15 days or less), Overdue
- Breakdown flow: Open, In progress, Working
- Priority score based on overdue days, breakdown history, open repairs and life-support use

## Priority score
- 10 points per breakdown
- Overdue: 30 + days overdue (maximum 30 extra)
- Due soon: 15
- Open repair: 25
- Life-support equipment: total is doubled

## Tech
HTML, CSS, JavaScript, Java (built-in HttpServer, no libraries).
Data is saved in `data.tsv`. Deployed on Render using Docker.

## Run it on your own computer (optional, JDK 17 or later)
Run these from the project folder:

    javac -d out src/MediTrackServer.java
    java -cp out MediTrackServer

Then open the address printed in the terminal.

This is a learning project and the sample data is made up.

## Future work
MySQL storage, login for nurses and engineers, email reminders.
