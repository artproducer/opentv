# Privacy

OpenTV includes no analytics SDK or crash reporter. The optional remote TV panel sends device metadata to the Supabase project configured by the app owner. Provider credentials stay on the TV unless the customer chooses phone QR setup; that flow sends credentials through the configured Supabase project, encrypted for the TV and encrypted at rest for the private administrator.

## What is stored, and where

Everything lives in a SQLite database in the app's private storage on your device:

- Your provider's address, username and password
- The channel, movie and series catalogue downloaded from your provider
- The guide (EPG)
- Your favourites, hidden channels and resume positions

By default none of it is uploaded. With QR setup and the optional remote panel, the initial provider login is also stored encrypted in that panel so the administrator can review it.

## Who your device talks to

Your provider and, if enabled by the app owner, the owner Supabase project for remote TV registration and management. Channel logos and posters are fetched
from whatever URLs your provider puts in its catalogue, which are usually its own servers but
may be third parties — that is your provider's choice, not ours.

## Cleartext HTTP

The app allows plain HTTP (`usesCleartextTraffic="true"`). The overwhelming majority of IPTV
panels are HTTP-only; refusing them would make the app useless to most of the people it is for.

Be aware of what that means: **on an HTTP connection, your provider username and password are
sent unencrypted**, and anyone able to observe the network between you and your provider can
read them. This is a property of how these services are built, not of OpenTV. If your provider
offers an HTTPS endpoint, use it.

## Uninstalling

Removing the app removes the database and everything in it.

## Reporting a privacy problem

Open an issue. If it involves something you would rather not post publicly, say so in the issue
without the details and a maintainer will arrange somewhere better.
