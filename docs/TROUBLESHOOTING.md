# Troubleshooting

Always read the **first** line with `ERROR`. The lines after it are often only results of the first problem.

| Message | Reason | Solution |
|---|---|---|
| `running scripts is disabled on this system` | Windows blocks scripts | `Set-ExecutionPolicy -Scope Process Bypass`, then try again in the same window |
| `Java was not found` | JDK missing or old window | Steps 1 to 3 in [INSTALLATION.md](INSTALLATION.md), then open a new window |
| `release version 21 not supported` | Maven uses an older Java | Check `echo $env:JAVA_HOME`. It must be a JDK 21 folder |
| `Could not transfer artifact` | No internet, or a company or college network blocks Maven | Use another network for the first start |
| `BankGuard cannot reach MySQL` | The service is stopped, or the port is wrong | `Start-Service MySQL84` in an administrator window. Check `DB_PORT` |
| `MySQL refused the user name or password` | `.env` does not match the MySQL user | Run `.\scripts\setup.ps1` again. It sets the password from `.env` |
| `MySQL refused the administrator login` | Wrong root password | Try the same password in Workbench |
| `The database does not exist yet` | Setup was not run | `.\scripts\setup.ps1` |
| `Your password does not satisfy the current policy requirements` | MySQL wants a stronger password for the user | Write a longer `DB_PASSWORD` with capital letters, numbers and a special character into `.env`, then run the setup again |
| `Table 'demo_database' already exists` | `seed.sql` was started twice by hand | Nothing is wrong. The demo data is already there |
| `JavaFX runtime components are missing` | A class other than `Main` was started in the IDE | Start `Main.java`, or use `.\scripts\run.ps1` |
| Login buttons for the demo are missing | `BANKGUARD_DEMO` is not `true` | Change it in `.env` and start again |
| The login is locked | Five wrong passwords | Wait 15 minutes, or let the administrator approve an unlock request |
| The PDF cannot be saved | The file is open in another program | Close it, or choose another name |

## Where is the log file?

`C:\Users\YOUR_NAME\.bankguard\logs\bankguard.log`

It contains technical errors, but no passwords, PINs or codes.

## Start again from zero

```powershell
.\scripts\reset-demo.ps1
```

This deletes all data in the demo database and loads fresh demo data. It works only if the database was created with demo data.
