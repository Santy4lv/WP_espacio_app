package com.espacio.backend.identity.application.port.in;

public interface AuthenticateUserUseCase {

    record LoginCommand(String username, String password) {}

    RegisterUserUseCase.AuthResult authenticate(LoginCommand command);
}
