# Installation on Windows, step by step

Plan about one hour for the first time. All commands are for **PowerShell**: press the Windows key, type `PowerShell`, press Enter.

## 1. Install Java JDK 21

1. Open <https://adoptium.net/temurin/releases/?version=21>.
2. Choose Windows, x64, JDK, `.msi`, and start the file.
3. In the installer, switch on **Set JAVA_HOME variable** and **Add to PATH**.
4. Open a **new** PowerShell window and check:

```powershell
java -version
```

The answer must start with `openjdk version "21...`. A newer version also works.

## 2. Configure JAVA_HOME

Skip this step if `echo $env:JAVA_HOME` shows a folder. Otherwise find the real folder name in `C:\Program Files\Eclipse Adoptium` and use it here:

```powershell
[Environment]::SetEnvironmentVariable('JAVA_HOME', 'C:\Program Files\Eclipse Adoptium\YOUR-JDK-FOLDER', 'User')
```

## 3. Configure the PATH

Skip this step if `java -version` works. Otherwise press Win + R, type `sysdm.cpl`, then *Advanced* → *Environment Variables* → *Path* → *Edit* → *New*, and enter `%JAVA_HOME%\bin`. Open a new PowerShell window.

## 4. Install IntelliJ IDEA

Download it from <https://www.jetbrains.com/idea/download/>. The free features are enough. VS Code with the *Extension Pack for Java* also works.

## 5. Install MySQL Community Server

1. Open <https://dev.mysql.com/downloads/mysql/> and choose version **8.4 LTS** and *Windows MSI Installer*.
2. Start the file. After the installation, *MySQL Configurator* opens.
3. Keep port `3306`, choose a **root password** and write it down.
4. Keep *Configure MySQL Server as a Windows Service* switched on. The usual service name is `MySQL84`.

## 6. Install MySQL Workbench

Download it from <https://dev.mysql.com/downloads/workbench/>. You need it only to look at the tables.

## 7. Start the MySQL service

```powershell
Get-Service MySQL*
```

If the status is *Stopped*, open PowerShell **as administrator**:

```powershell
Start-Service MySQL84
```

## 8. to 12. Database, user, password and settings

### The easy way

Unpack the ZIP, for example to `C:\Projects\BankGuard`, and run:

```powershell
cd C:\Projects\BankGuard
Set-ExecutionPolicy -Scope Process Bypass
.\scripts\setup.ps1
```

The script asks for the MySQL root password and then does these steps:

- writes `.env` with a random password for the application (steps 10 and 12)
- creates the database `bankguard_db` (step 8)
- creates the user `bankguard_user` with limited rights (step 9)
- creates tables, indexes and demo data (step 11)

`Set-ExecutionPolicy -Scope Process` allows scripts only in this one window.

### The manual way with Workbench

1. Open `database\setup.sql`. Replace `CHANGE_THIS_PASSWORD` by your own password. Do not save this change in Git.
2. Run the files in this order: `setup.sql`, `schema.sql`, `migrations\V2__verification_challenges.sql`, `indexes.sql`, `grants.sql`, `seed.sql`. Before the migration file, run `USE bankguard_db;`.
3. Copy the settings file and enter the same password in it:

```powershell
Copy-Item .env.example .env
notepad .env
```

## 13. Import the project

IntelliJ: *File* → *Open* → choose the folder that contains `pom.xml` → *Trust Project*. Then *File* → *Project Structure* → *SDK* → choose version 21.

## 14. Download the libraries

This happens automatically at the first start. You need the internet for it only once:

```powershell
.\mvnw.cmd dependency:resolve
```

You do not have to install Maven. `mvnw.cmd` downloads the right version.

## 15. Run the application

```powershell
.\scripts\run.ps1
```

or

```powershell
.\mvnw.cmd clean javafx:run
```

In IntelliJ, open `src/main/java/com/bankguard/Main.java` and press the green triangle.

## 16. Run the tests

```powershell
.\mvnw.cmd clean test
.\scripts\test.ps1 -Integration
```

The first command needs no database. The second one creates `bankguard_test` and never touches your main database.

## 17. If something does not work

See [TROUBLESHOOTING.md](TROUBLESHOOTING.md).

## 18. Push the project to GitHub

Create an empty repository on GitHub first. Then, in the project folder:

```bash
git init
git add .
git status
git commit -m "Initial commit - BankGuard Java Banking System"
git branch -M main
git remote add origin YOUR_GITHUB_REPOSITORY_URL
git push -u origin main
```

Check before `git commit`:

- [ ] `git status` does **not** list `.env`, `target/`, `dist/` or `*.log`
- [ ] `database/setup.sql` still contains `CHANGE_THIS_PASSWORD`
- [ ] No own password in the code: `git grep -n "DB_PASSWORD="` shows only `.env.example`, the documentation and `setup.ps1`
- [ ] No real names, phone numbers or account numbers in screenshots
- [ ] `.\mvnw.cmd clean test` works

Was a password pushed by mistake? Deleting the file is not enough, because Git keeps the history. Change the password in MySQL at once.

## Build a Windows application (optional)

`jpackage` is part of the JDK. It puts BankGuard, the JavaFX libraries and a small Java runtime into one folder.

```powershell
.\scripts\package.ps1
```

The result is `dist\BankGuard\BankGuard.exe`. For a real installer, install the WiX Toolset 3 from <https://github.com/wixtoolset/wix3/releases>, add its `bin` folder to the PATH and run:

```powershell
.\scripts\package.ps1 -Installer
```

**MySQL is not included.** On another computer:

1. Install MySQL (steps 5 and 7).
2. Copy the project folder and run `.\scripts\setup.ps1` there. This also creates `.env`.
3. The packaged application looks for its settings in the user folder. Copy the file there:

```powershell
New-Item -ItemType Directory -Force "$env:USERPROFILE\.bankguard"
Copy-Item .env "$env:USERPROFILE\.bankguard\.env"
```

4. Start `BankGuard.exe`.
