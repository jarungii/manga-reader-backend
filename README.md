# Manga Reader — Backend

A RESTful backend application for a manga reading platform, written in Scala 3 using functional programming principles and the Typelevel ecosystem.

The application provides an API for managing manga, chapters, and pages, as well as user registration, authentication, and role-based access control.

The project focuses on type safety, functional error handling, separation of concerns, and asynchronous, effectful programming.

## Features

- Manga and chapter management (CRUD operations)
- Manga page uploading, storage, and retrieval
- User registration and authentication
- JWT-based authentication
- Role-based access control (Reader and Moderator)
- Request validation with error accumulation
- PostgreSQL database integration
- Pagination
- Local file storage for manga pages
- Database error handling

## Tech Stack

| Technology | Purpose |
|---|---|
| Scala 3 | Programming language |
| Cats | Functional programming abstractions |
| Cats Effect | Effect management and concurrency |
| http4s | HTTP server and REST API |
| Doobie | Functional database access |
| Circe | JSON encoding and decoding |
| PostgreSQL | Relational database |
| HikariCP | Database connection pooling |
| Java JWT | JWT generation and verification |
| sbt | Build and dependency management |

## Architecture

The project follows a layered architecture with separated responsibilities:

- **Routes** — HTTP request handling and response generation.
- **Repositories** — database queries and persistence logic.
- **Models** — domain entities and data types.
- **Requests** — incoming request DTOs and validation.
- **Security** — authentication, authorization, and JWT management.
- **Storage** — manga page file management.
- **Database** — database configuration and error handling.

## Project Goals

This project was created to gain practical experience in backend development with Scala and explore functional programming approaches to building real-world web applications.

The main areas of focus are:

- Building RESTful APIs
- Managing side effects with Cats Effect
- Working with relational databases and transactions
- Implementing authentication and authorization
- Designing maintainable and type-safe application architecture
- Handling validation and application errors in a functional way

## Project Status

Currently under active development.