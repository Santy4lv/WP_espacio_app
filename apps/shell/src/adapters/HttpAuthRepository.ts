import { GatewayClient } from "./GatewayClient";

export type LocalUserRole = "TENANT" | "LANDLORD";

export interface LocalAuthResponse {
  accessToken: string;
  tokenType: string;
  expiresAt: string;
  user: {
    userId: string;
    username: string;
    role: string;
    createdAt: string;
  };
}

export interface AuthRepository {
  register(input: {
    username: string;
    password: string;
    role: LocalUserRole;
  }): Promise<LocalAuthResponse>;
  login(input: {
    username: string;
    password: string;
  }): Promise<LocalAuthResponse>;
}

export class HttpAuthRepository implements AuthRepository {
  private readonly client: GatewayClient;

  constructor(client: GatewayClient = new GatewayClient()) {
    this.client = client;
  }

  register(input: {
    username: string;
    password: string;
    role: LocalUserRole;
  }): Promise<LocalAuthResponse> {
    return this.client.request<LocalAuthResponse>(
      "/api/v1/auth/register",
      {
        method: "POST",
        body: JSON.stringify(input),
      },
      { suppressGlobalAuthError: true }
    );
  }

  login(input: {
    username: string;
    password: string;
  }): Promise<LocalAuthResponse> {
    return this.client.request<LocalAuthResponse>(
      "/api/v1/auth/login",
      {
        method: "POST",
        body: JSON.stringify(input),
      },
      { suppressGlobalAuthError: true }
    );
  }
}
