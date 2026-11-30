# Sea & Tea Tours Backend

A comprehensive Spring Boot backend for the Sea & Tea Tours platform - "The Upwork for Travel Guides in Sri Lanka".

## 🚀 Features

- **User Management**: Registration, authentication, and profile management
- **Guide Management**: Guide profiles, specialties, languages, and verification
- **Tour Management**: Tour creation, search, and management
- **Booking System**: Tour booking with real-time updates
- **Payments**: Not collected on the site for MVP 1. Guide onboarding is a one-time fee paid off the site. Stripe checkout remains in the API for a later release.
- **Review System**: Tour and guide reviews
- **Real-time Communication**: WebSocket for instant updates
- **File Storage**: AWS S3 integration for images
- **Email Notifications**: Automated email notifications
- **Security**: JWT-based authentication with Spring Security

## 🛠️ Tech Stack

- **Framework**: Spring Boot 3.2+
- **Database**: PostgreSQL
- **Authentication**: JWT + Spring Security
- **Payment**: Stripe is present for a later release. MVP 1 does not charge through the site.
- **File Storage**: AWS S3
- **Real-time**: WebSocket
- **Documentation**: OpenAPI 3.0 (Swagger)
- **Build Tool**: Maven
- **Java Version**: 17

## 📋 Prerequisites

- Java 17 or higher
- Maven 3.6+
- PostgreSQL 15+

## 🚀 Quick Start

### Option 1: Using Maven (Recommended)

1. **Clone the repository**
   ```bash
   git clone <repository-url>
   cd seaandtea-backend
   ```

2. **Start the application**
   ```bash
   mvn -pl seaandtea-application -am spring-boot:run
   ```

3. **Access the application**
   - API: http://localhost:8080/api/v1
   - Swagger UI: http://localhost:8080/swagger-ui/index.html
   - Health Check: http://localhost:8080/actuator/health

### Option 2: Local Development

1. **Set up PostgreSQL**
   ```sql
   CREATE DATABASE seaandtea_dev;
   CREATE USER postgres WITH PASSWORD 'password';
   GRANT ALL PRIVILEGES ON DATABASE seaandtea_dev TO postgres;
   ```

2. **Configure environment variables**
   ```bash
   export DB_USERNAME=postgres
   export DB_PASSWORD=password
   export JWT_SECRET=your-secret-key-here
   ```

4. **Build and run**
   ```bash
   mvn clean install -pl seaandtea-application -am
   mvn -pl seaandtea-application spring-boot:run
   ```

## 🔧 Configuration

### Environment Variables

| Variable | Description | Default |
|----------|-------------|---------|
| `DB_USERNAME` | PostgreSQL username | `postgres` |
| `DB_PASSWORD` | PostgreSQL password | `password` |
| `JWT_SECRET` | JWT signing secret | `your-secret-key-here` |
| `STRIPE_SECRET_KEY` | Stripe secret key | - |
| `STRIPE_PUBLISHABLE_KEY` | Stripe publishable key | - |
| `AWS_ACCESS_KEY` | AWS access key | - |
| `AWS_SECRET_KEY` | AWS secret key | - |
| `MAIL_USERNAME` | Email username | - |
| `MAIL_PASSWORD` | Email password | - |
| `GOOGLE_CLIENT_ID` | Google OAuth client id | - |
| `GOOGLE_CLIENT_SECRET` | Google OAuth client secret | - |
| `FACEBOOK_CLIENT_ID` | Facebook app id | - |
| `FACEBOOK_CLIENT_SECRET` | Facebook app secret | - |
| `APP_FRONTEND_URL` | Frontend origin used when the browser return address is missing | `http://localhost:3000` |

### Application Profiles

- **dev**: Development configuration with H2 database
- **prod**: Production configuration with PostgreSQL

## 📚 API Documentation

Once the application is running, you can access:

- **Swagger UI**: http://localhost:8080/swagger-ui/index.html
- **OpenAPI JSON**: http://localhost:8080/v3/api-docs

## 🗄️ Database Schema

The application uses the following main entities:

- **Users**: User accounts and authentication
- **Guides**: Guide profiles and verification
- **Tours**: Tour offerings and details
- **Bookings**: Tour reservations
- **Reviews**: Tour and guide ratings
- **Payments**: Payment transactions
- **Messages**: User communication

## 🔐 Security

- JWT-based authentication
- Google and Facebook sign-in (same account when the provider confirms the email)
- Role-based access control (USER, GUIDE, ADMIN)
- Password encryption with BCrypt
- CORS configuration
- Input validation and sanitization

### Google and Facebook

Add the client id and secret to the API environment (`seaandtea-backend/.env.local` for local runs). Register these redirect URIs on the Google Cloud OAuth client and the Facebook Login app. They point at the API, not the React app:

- `http://localhost:8080/login/oauth2/code/google`
- `http://localhost:8080/login/oauth2/code/facebook`
- `https://<api-host>/login/oauth2/code/google`
- `https://<api-host>/login/oauth2/code/facebook`

Google needs the openid, profile, and email scopes. Facebook needs email and public_profile. A verified provider email signs in to an existing account with that email, or creates a traveler account. Email and password sign-in is unchanged.

## 🌐 Public API Endpoints

The following endpoints are accessible without authentication for public browsing:

### Guide Discovery
- **`GET /api/v1/guides/verified`** - Get all verified guides
- **`GET /api/v1/guides/verified/paginated`** - Get verified guides with pagination and sorting

### Tour Discovery
- **`GET /api/v1/tours/public/verified`** - Get all verified tours
- **`GET /api/v1/tours/public/verified/paginated`** - Get verified tours with pagination and sorting

These endpoints allow anyone to:
- Browse available verified guides and their profiles
- View guide specialties, languages, and ratings
- Discover active tours from verified guides
- Access tour information without registration
- Sort and paginate results for better user experience

For detailed API documentation, see:
- [PUBLIC_GUIDE_ENDPOINTS.md](PUBLIC_GUIDE_ENDPOINTS.md)
- [PUBLIC_TOURS_ENDPOINTS.md](PUBLIC_TOURS_ENDPOINTS.md)

## 🧪 Testing

```bash
# Run all tests
mvn test

# Run tests with coverage
mvn test jacoco:report

# Run integration tests
mvn verify
```

## 📦 Building

```bash
# Build every module and the runnable JAR
mvn clean package
```

## 🚀 Deployment

### Vercel

The API is the `seaandtea-api` container project. Production is `https://seaandtea-api.vercel.app`. Vercel builds `Dockerfile` on each push to `main`.

### Traditional Deployment

1. Build the JAR file: `mvn clean package`
2. Upload `seaandtea-application/target/seaandtea-backend.jar` to your server
3. Run: `java -jar seaandtea-backend.jar --spring.profiles.active=prod`

## 📊 Monitoring

- Health checks at `/actuator/health`
- Metrics at `/actuator/metrics`
- Application info at `/actuator/info`

## 🤝 Contributing

1. Fork the repository
2. Create a feature branch
3. Make your changes
4. Add tests
5. Submit a pull request

## 📄 License

This project is licensed under the MIT License - see the LICENSE file for details.

## 🆘 Support

For support and questions:

- Email: info@seaandtea.com
- Documentation: [API Docs](http://localhost:8080/swagger-ui/index.html)
- Issues: [GitHub Issues](https://github.com/your-org/seaandtea-backend/issues)

## 🔄 Changelog

### Version 1.0.0
- Initial release
- Core user management
- Guide and tour management
- Booking system
- Payment integration
- Real-time communication

