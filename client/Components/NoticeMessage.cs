using Delivery.Client.Services;

namespace Delivery.Client.Components;

// En besked øverst på siden: grøn ved succes, rød ved afvisning fra serveren.
public record NoticeMessage(string Title, string Body, string? Detail, bool IsError)
{
    public static NoticeMessage Ok(string title, string body) => new(title, body, null, false);

    public static NoticeMessage From(ApiException e) =>
        new(Format.ErrorTitle(e.StatusCode), e.Message, $"Svar fra serveren: HTTP {e.StatusCode}", true);
}
