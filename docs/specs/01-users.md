# Accounts and signing in

An account lets a person sign in and gives them one role. An account may belong to an employee or to a student; then the "mine" and "me" routes (my attendance, my study plan, my payslips) work for it.

## Words

- **Role**: what an account may do.

  | Role | Does |
  |---|---|
  | `admin` | everything: accounts, settings, approving the payroll |
  | `academic` | the academic office (BAAK): programs, courses, students, classes, graduations |
  | `finance` | tuition: rates, invoices, payments |
  | `hr` | employees, lecturers, attendance, leaves, preparing the payroll |
  | `staff` | their own attendance, leaves and payslips. For everyone who works here and needs nothing else |
  | `lecturer` | what `staff` does, and their own classes, grades and advisees |
  | `student` | their own study plans, results, invoices and graduation |

- **Token**: the text that proves who is signed in (a JSON web token, RS256). It works for `ACCESS_TOKEN_AGE_MINUTES`.

## Rules

- **USR-01** Every route but signing in, `/ping` and `/health` needs a token that we signed, that hasn't expired and that wasn't signed out, of an account with one of the route's roles. The role is read from the account at each request, so a change works at once.
- **USR-02** A wrong username and a wrong password get the same answer, after the same time, so nobody can find out which usernames exist.
- **USR-03** After `LOGIN_MAX_FAILED_ATTEMPTS` wrong passwords in a row the account locks for `LOGIN_LOCKOUT_MINUTES`. Until then even the right password is refused.
- **USR-04** A new password, whoever set it, and a deletion end every sign-in of the account.
- **USR-05** Admins can't delete their own account or change their own role, so there is always an admin.
- **USR-06** A username is 3 to 50 letters, digits, dots, dashes or underscores, unique whatever its case. A password is 8 to 100 characters, sent in base64, stored only as a hash and never shown.
- **USR-07** A lecturer's account belongs to an employee, a student's account to a student, and nobody else's to a student. An employee and a student have one account each.

## Routes

| Route | Who | What |
|---|---|---|
| `POST /v1/users/sign_in` | public | answers the token, its end and the account |
| `DELETE /v1/users/sign_out` | everyone signed in | ends this sign-in |
| `GET /v1/users/me` | everyone signed in | the own account |
| `PUT /v1/users/me/password` | everyone signed in | `current_password`, `new_password` |
| `GET /v1/users` | admin | filters: `q`, `role` |
| `POST /v1/users` | admin | `username`, `full_name`, `role`, `employee_id` or `student_id`, `password` |
| `GET /v1/users/{id}` | admin | one account |
| `PUT /v1/users/{id}` | admin | like creating, without the password |
| `PUT /v1/users/{id}/password` | admin | `new_password` |
| `DELETE /v1/users/{id}` | admin | the account can't sign in any more |

## Example

```sh
# "cmFoYXNpYTEyMw==" is "rahasia123" in base64
curl -X POST localhost:8080/v1/users/sign_in -d '{"username": "admin", "password": "cmFoYXNpYTEyMw=="}'
```

The first admin is made on the command line: `java -jar target/siakad.jar account create_admin admin "Roy Situmorang"`.

## Where to look

`UserController` → `UserSanitizer` → `UserService` → `UserRepository`; `TokenService` signs and checks tokens; `ApiServer.answer` checks the role. Tables: `users`, `access_tokens`. Tests: `UserApiTest`, `TokenServiceTest`, `RouterTest`, `SanitizerTest`.
