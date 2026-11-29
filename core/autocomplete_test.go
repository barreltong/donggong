package core

import (
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"strings"
	"testing"
)

type suggestionTransport func(*http.Request) (*http.Response, error)

func (f suggestionTransport) RoundTrip(req *http.Request) (*http.Response, error) { return f(req) }

func suggestionTestClient(body string, visit func(*http.Request)) *hitomiClient {
	return newHitomiClient(&dpiEngine{client: &http.Client{Transport: suggestionTransport(func(req *http.Request) (*http.Response, error) {
		visit(req)
		return &http.Response{StatusCode: http.StatusOK, Header: make(http.Header), Body: io.NopCloser(strings.NewReader(body))}, nil
	})}})
}

func TestAutocompleteRequestsKeepNamespaceAndNameCharacters(t *testing.T) {
	cases := []struct{ query, path string }{
		{"artist:Ak", "/artist/a/k.json"},
		{"artist:", "/artist.json"},
		{"artist:a", "/artist/a.json"},
		{" -ARTIST: Some Name ", "/artist/s/o/m/e/_/n/a/m/e.json"},
		{"artist:some_name", "/artist/s/o/m/e/_/n/a/m/e.json"},
		{"artist:a.b/c", "/artist/a/dot/b/slash/c.json"},
		{"artist:名字", "/artist/%E5%90%8D/%E5%AD%97.json"},
		{"group:ab", "/group/a/b.json"},
		{"series:ab", "/parody/a/b.json"},
		{"full color", "/global/f/u/l/l/_/c/o/l/o/r.json"},
	}
	for _, tc := range cases {
		t.Run(tc.query, func(t *testing.T) {
			calls := 0
			client := suggestionTestClient(`[]`, func(req *http.Request) {
				calls++
				if got := req.URL.EscapedPath(); got != tc.path {
					t.Fatalf("자동완성 경로가 다릅니다: %s, 예상: %s", got, tc.path)
				}
			})
			if _, err := client.GetTagSuggestions(tc.query); err != nil || calls != 1 {
				t.Fatalf("요청이 완료되지 않았습니다: 호출=%d, 오류=%v", calls, err)
			}
		})
	}
}

func TestAutocompleteFiltersBeforeLimitingAndDeduplicating(t *testing.T) {
	items := make([][]any, 0)
	for i := 0; i < 25; i++ {
		items = append(items, []any{fmt.Sprintf("other_%d", i), 100, "tag"})
	}
	items = append(items, []any{"saved_artist", "42", "artist"}, []any{"saved_artist", 42, "artist"})
	for i := 0; i < 35; i++ {
		items = append(items, []any{fmt.Sprintf("artist_%d", i), i + 1000, "artist"})
	}
	body, _ := json.Marshal(items)
	client := suggestionTestClient(string(body), func(*http.Request) {})
	results, err := client.GetTagSuggestions("artist:sa")
	if err != nil || len(results) != 30 || results[0].Tag != "saved_artist" || results[0].Count != 42 {
		t.Fatalf("작가 후보가 누락되었습니다: 결과 수=%d, 오류=%v", len(results), err)
	}
	for _, result := range results {
		if result.Type != "artist" {
			t.Fatalf("다른 분류의 후보가 포함되었습니다: %s", result.Type)
		}
	}
}

func TestAutocompleteInvalidQueriesDoNotMakeRequests(t *testing.T) {
	client := suggestionTestClient(`[]`, func(*http.Request) { t.Fatal("빈 입력이나 알 수 없는 분류에 요청했습니다") })
	for _, query := range []string{"", " ", "-", "unknown:ab", ":ab"} {
		results, err := client.GetTagSuggestions(query)
		if err != nil || len(results) != 0 {
			t.Fatalf("잘못된 입력을 처리하지 못했습니다: %q", query)
		}
	}
}

func TestArtistAutocompleteIntegration(t *testing.T) {
	client := newHitomiClient(newDPIEngine())
	for _, query := range []string{"artist:", "artist:a", "artist:ak"} {
		t.Run(query, func(t *testing.T) {
			results, err := client.GetTagSuggestions(query)
			if err != nil || len(results) == 0 {
				t.Fatalf("실제 작가 자동완성 응답을 받지 못했습니다: %v", err)
			}
			for _, result := range results {
				if result.Type != "artist" {
					t.Fatalf("작가가 아닌 후보가 반환되었습니다: %s", result.Type)
				}
			}
			t.Logf("작가 전용 자동완성 응답 확인: %d개", len(results))
		})
	}
}
