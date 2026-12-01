from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    internal_token: str = "splitgraph-internal-dev-token"
    llm_base_url: str = "http://localhost:1234/v1"
    llm_api_key: str = "lm-studio"
    llm_model: str = "local-model"
    llm_timeout_seconds: float = 20.0
    max_upload_bytes: int = 10 * 1024 * 1024

    model_config = SettingsConfigDict(env_prefix="SPLITGRAPH_AI_")


settings = Settings()
