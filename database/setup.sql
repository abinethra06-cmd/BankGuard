-- Step 1: run this as an administrator (for example root) in MySQL Workbench.
-- Easier: scripts\setup.ps1 does all steps for you.
-- Before you run it, replace CHANGE_THIS_PASSWORD by your own password. Do not save the changed file in Git.

CREATE DATABASE IF NOT EXISTS bankguard_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'bankguard_user'@'localhost' IDENTIFIED BY 'CHANGE_THIS_PASSWORD';

-- Step 2: run schema.sql
-- Step 3: run migrations/V2__verification_challenges.sql (select bankguard_db first: USE bankguard_db;)
-- Step 4: run indexes.sql
-- Step 5: run grants.sql
-- Step 6 (optional): run seed.sql for the demonstration data
