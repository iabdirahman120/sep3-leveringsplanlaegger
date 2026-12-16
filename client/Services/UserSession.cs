using Delivery.Contracts;

namespace Delivery.Client.Services;

// Hvem er logget ind i denne fane. Kun til visning: hvilken side, hvilket navn.
// Sikkerheden ligger i Java, som tjekker sessionen på hvert kald.
public class UserSession(Api api)
{
    public UserDto? Current { get; private set; }

    public event Action? Changed;

    public async Task<UserDto?> LoadAsync()
    {
        Current ??= await api.MeAsync();
        Changed?.Invoke();
        return Current;
    }

    public void Set(UserDto? user)
    {
        Current = user;
        Changed?.Invoke();
    }
}
