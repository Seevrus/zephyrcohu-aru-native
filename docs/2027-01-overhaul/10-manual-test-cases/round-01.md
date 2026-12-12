App user used for testing: xxx
Integra user used for testing: yyy

User xxx without 'I' role got a 401.
User yyy was able to log in successfully.

List Activation Requests endpoint requires AM role. Good.

- Activation Screen
  - nice to have: same layout as login. User can either select the company, or if you deem it unsecure, at least have two input fields for the user and company codes
  - then the request mapping can put together the username@companycode input (just like the old login did)
  - at least in my phone, the view was not keyboard safe
  - Button "Új kérés indítása" is not centered
  - FE and BE fingerprint is the same
  - code has turned out to be case insensitive: 'wyA@003' worked well for 'wya'
- Activation code screen:
  - should clearly display what the user typed in. If in the case of a typo the Integra admin does not see the request, they can work out together that that was the problem. After all, it is easy to make a typo on a phone tapping session
  - if the fingerprint is too wide, would be large to break it around the dash, not just one char going to a new line
- Pattern set screen:
  - when the user selects a choice, they can't go back
  - when the error card disappears, both the pin pad and the pattern selection jumps up. Would be nice to fix their position (e.g. by moving the error message below them)
  - when the pattern is OK, it disappears, loading, then reappears for a bit, then loading, then we get to the main screen
- List devices
  - lists all users with `null` devices. Would be enough to display only users with devices.
  - When will app version update? Is that up to date or frozen at the time of activation? In the latter case, it does not mean much in this GET endpoint

### Email formats

Update the email formatting.

- should be formal, like the app language itself ("magázódás" (HU))

An example email from out website:

```html
<x-mail.layout>
  <p>Tisztelt Felhasználónk!</p>
  <p>
    Ezt a levelet azért küldjük, mert honlapunkon jelezte, hogy elfelejtette
    jelszavát. Új jelszó létrehozásához kérjük
    <a
      href="https://zephyr.co.hu/profil/jelszo_helyreallit?email={{ $email }}&code={{ $code }}"
      style="color: rgb(51, 51, 51); text-shadow: 1px 1px 2px rgba(0, 0, 0, 0.5); background-color: rgba(245, 245, 245, 1);"
      >kattintson ide</a
    >.
  </p>
  <p>Fontos: a link 30 percig használható fel, később újat kell igényelnie.</p>
  <p>
    Amennyiben nem Ön kérte jelszavának helyreállítását, kérjük tekintse ezt a
    levelet tárgytalannak.
  </p>
  <p>
    Amennyiben bármilyen kérdése merülne fel, kérjük vegye fel velünk a
    kapcsolatot az
    <a
      href="mailto:info@zephyr.co.hu"
      style="color: rgb(51, 51, 51); text-shadow: 1px 1px 2px rgba(0, 0, 0, 0.5); background-color: rgba(245, 245, 245, 1);"
      >info@zephyr.co.hu</a
    >
    címen.
  </p>
  <p style="margin-bottom: 0;">Tisztelettel,</p>
  <p style="margin-top: 0;">
    Zephyr Számítástechnikai Fejlesztő és Gazdasági Szolgáltató Bt.
  </p>
</x-mail.layout>
```

layout.blade.php

```html
<div>
  <div style="border-bottom: 3px solid rgb(0, 0, 128);">
    <img
      style="height: 4rem;"
      src="https://zephyr.co.hu/assets/logo.png"
      alt="Zephyr Bt. Logo"
    />
  </div>
  <div
    style="background-color: #d7e3ff; padding: 1rem; font-family: sans-serif; font-size: 14px;"
  >
    {{ $slot }}
  </div>
</div>
```

This is relevant for the old email as well. Especially that the logo has moved since.
The good thing about the current email is how the code is styled, let's keep that part :)
