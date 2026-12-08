import java.util.ArrayList;

public class SearchFixtures {
    public static ArrayList<Video> load() {
        ArrayList<Video> videos = new ArrayList<>();
        // Deliberately out of ID order to exercise the ranking tie-breaker.
        videos.add(new Video(2, "Cricket six replay",
                "Cricket fans cheer as the batter hits a six.", "match-a-over-19-six"));
        videos.add(new Video(1, "Cricket six highlight",
                "A cricket batter sends the ball for six.", "match-a-over-19-six"));
        // Transcript-only match for 'cricket six'; a DIFFERENT moment in the same match.
        videos.add(new Video(3, "An unforgettable finish",
                "In cricket the final ball goes for six. Six!", "match-a-final-ball"));
        videos.add(new Video(4, "Cricket batting tutorial",
                "Practice footwork in cricket and learn to hit a six.", "batting-tutorial"));
        videos.add(new Video(5, "Captain interview",
                "The captain discusses cricket tactics after the match.", "captain-interview"));
        videos.add(new Video(6, "Football goal",
                "A striker scores a football goal in the final minute.", "football-final-goal"));
        videos.add(new Video(7, "Six practice drills",
                "Improve balance and timing with these exercises.", "practice-drills"));
        return videos;
    }
}

