using Delivery.Contracts;

namespace Delivery.Client.Services;

// Danske tekster og datoformater. Kun visning, ingen regler.
public static class Format
{
    private static readonly Dictionary<string, string> Labels = new()
    {
        ["PENDING"] = "Afventer",
        ["ASSIGNED"] = "Tildelt",
        ["PICKED_UP"] = "Afhentet",
        ["IN_TRANSIT"] = "Undervejs",
        ["DELIVERED"] = "Leveret",
        ["FAILED"] = "Mislykket",
        ["CANCELLED"] = "Annulleret",
    };

    private static readonly string[] Days = ["Søndag", "Mandag", "Tirsdag", "Onsdag", "Torsdag", "Fredag", "Lørdag"];
    private static readonly string[] Months =
        ["januar", "februar", "marts", "april", "maj", "juni", "juli", "august", "september", "oktober", "november", "december"];

    public static string Status(string status) => Labels.TryGetValue(status, out var label) ? label : status;

    public static string Warehouse(string id)
    {
        var name = id.StartsWith("lager-") ? id[6..] : id;
        return name.Length == 0 ? id : char.ToUpperInvariant(name[0]) + name[1..];
    }

    public static string Window(OrderDto order) =>
        DateTimeOffset.TryParse(order.DeliveryWindowStart, out var start)
        && DateTimeOffset.TryParse(order.DeliveryWindowEnd, out var end)
            ? $"{start.ToLocalTime():dd/MM HH:mm}-{end.ToLocalTime():HH:mm}"
            : "";

    public static string Time(string iso) =>
        DateTimeOffset.TryParse(iso, out var t) ? t.ToLocalTime().ToString("dd/MM HH:mm") : iso;

    public static string Products(OrderDto order) =>
        string.Join(", ", order.Lines.Select(l => l.Quantity > 1 ? $"{l.Quantity} x {l.ProductName}" : l.ProductName));

    public static string Today
    {
        get
        {
            var d = DateTime.Now;
            return $"{Days[(int)d.DayOfWeek]} {d.Day}. {Months[d.Month - 1]}";
        }
    }

    // Javas fejlkode oversat til en overskrift, brugeren forstår.
    public static string ErrorTitle(int statusCode) => statusCode switch
    {
        400 => "Der mangler noget",
        403 => "Det har du ikke adgang til",
        404 => "Findes ikke",
        409 => "Ordren er ændret af en anden",
        422 => "Reglerne tillader det ikke",
        _ => "Serveren afviste ændringen",
    };
}
