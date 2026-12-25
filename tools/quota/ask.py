import urllib.parse,json,os,subprocess,sys,urllib.request,urllib.error,datetime
out=[]
def tok(path):
    from google.oauth2 import service_account
    from google.auth.transport.requests import Request
    c=service_account.Credentials.from_service_account_file(path,scopes=["https://www.googleapis.com/auth/cloud-platform"]); c.refresh(Request()); return c.token
def get(t,url):
    r=urllib.request.Request(url,headers={"Authorization":"Bearer "+t})
    try: return json.load(urllib.request.urlopen(r,timeout=60))
    except urllib.error.HTTPError as e: return {"http":e.code,"body":e.read().decode()[:900]}
    except Exception as e: return {"err":str(e)}
now=datetime.datetime.now(datetime.timezone.utc)
since=now-datetime.timedelta(hours=60)
f=lambda d:d.strftime("%Y-%m-%dT%H:%M:%SZ")
for name in ("main","spare"):
    p=sys.argv[1]+"/"+name+".json"; pr=json.load(open(p))["project_id"]; t=tok(p); d={"name":name}
    d["quota"]=get(t,f"https://serviceusage.googleapis.com/v1beta1/projects/{pr}/services/testing.googleapis.com/consumerQuotaMetrics?view=FULL")
    d["billing"]=get(t,f"https://cloudbilling.googleapis.com/v1/projects/{pr}/billingInfo")
    d["firebase"]=get(t,f"https://firebase.googleapis.com/v1beta1/projects/{pr}")
    for k,m in (("rate","serviceruntime.googleapis.com/quota/rate/net_usage"),("alloc","serviceruntime.googleapis.com/quota/allocation/usage"),("limit","serviceruntime.googleapis.com/quota/limit"),("exceeded","serviceruntime.googleapis.com/quota/exceeded")):
        q=urllib.parse.quote(f'metric.type="{m}" AND resource.labels.service="testing.googleapis.com"')
        d[k]=get(t,f"https://monitoring.googleapis.com/v3/projects/{pr}/timeSeries?filter={q}&interval.startTime={f(since)}&interval.endTime={f(now)}&pageSize=2000")
    hist=get(t,f"https://toolresults.googleapis.com/toolresults/v1beta3/projects/{pr}/histories?pageSize=50"); d["hist"]=hist if "histories" not in hist else len(hist["histories"])
    d["runs"]=[]
    for h in hist.get("histories",[]):
        page=""
        for _ in range(4):
            e=get(t,f"https://toolresults.googleapis.com/toolresults/v1beta3/projects/{pr}/histories/{h['historyId']}/executions?pageSize=25"+(f"&pageToken={page}" if page else ""))
            for x in e.get("executions",[]):
                c=int(x.get("creationTime",{}).get("seconds",0))
                if c<since.timestamp(): continue
                s=get(t,f"https://toolresults.googleapis.com/toolresults/v1beta3/projects/{pr}/histories/{h['historyId']}/executions/{x['executionId']}/steps")
                d["runs"].append({"at":c,"end":x.get("completionTime"),"state":x.get("state"),"steps":[{"dim":y.get("dimensionValue"),"run":y.get("runDuration"),"dev":y.get("deviceUsageDuration"),"out":y.get("outcome")} for y in s.get("steps",[])]})
            page=e.get("nextPageToken","")
            if not page: break
    out.append(d)
open("got.json","w").write(json.dumps(out))
print("ok")
